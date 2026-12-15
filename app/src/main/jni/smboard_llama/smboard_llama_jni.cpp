#include <jni.h>
#include <android/log.h>
#include <llama.h>
#include <algorithm>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "SMBoardLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
    std::mutex g_mutex;
    llama_model * g_model = nullptr;
    llama_context * g_ctx = nullptr;
    std::string g_loaded_path;
    bool g_backend_ready = false;

    void silent_log_callback(enum ggml_log_level, const char *, void *) {}

    void clear_kv_cache(llama_context * ctx) {
        if (!ctx) return;
#if SM_MEM_CLEAR_MODE == 1
        llama_memory_clear(llama_get_memory(ctx), true);
#elif SM_MEM_CLEAR_MODE == 2
        llama_kv_self_clear(ctx);
#elif SM_MEM_CLEAR_MODE == 3
        llama_kv_cache_clear(ctx);
#endif
    }

    void unload_locked() {
        if (g_ctx) {
            llama_free(g_ctx);
            g_ctx = nullptr;
        }
        if (g_model) {
#if SM_MODEL_API_V2 == 1
            llama_model_free(g_model);
#else
            llama_free_model(g_model);
#endif
            g_model = nullptr;
        }
        g_loaded_path.clear();
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_helium314_keyboard_keyboard_SMBoardLlamaBridge_nativeLoadModel(
    JNIEnv * env,
    jobject /*thiz*/,
    jstring jpath,
    jint jthreads
) {
    if (!jpath) return JNI_FALSE;
    const char * cpath = env->GetStringUTFChars(jpath, nullptr);
    std::string path(cpath ? cpath : "");
    env->ReleaseStringUTFChars(jpath, cpath);
    if (path.empty()) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_model && g_ctx && g_loaded_path == path) {
        return JNI_TRUE;
    }
    unload_locked();

    if (!g_backend_ready) {
        llama_log_set(silent_log_callback, nullptr);
        llama_backend_init();
        g_backend_ready = true;
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    mparams.use_mmap = true;
    mparams.use_mlock = false;

#if SM_MODEL_API_V2 == 1
    g_model = llama_model_load_from_file(path.c_str(), mparams);
#else
    g_model = llama_load_model_from_file(path.c_str(), mparams);
#endif
    if (!g_model) {
        LOGE("Failed to load GGUF model: %s", path.c_str());
        return JNI_FALSE;
    }

    int threads = std::max(1, std::min((int)jthreads, 6));
    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = 512;
    cparams.n_batch = 512;
    cparams.n_ubatch = 256;
    cparams.n_threads = threads;
    cparams.n_threads_batch = threads;
    cparams.no_perf = true;

#if SM_MODEL_API_V2 == 1
    g_ctx = llama_init_from_model(g_model, cparams);
#else
    g_ctx = llama_new_context_with_model(g_model, cparams);
#endif
    if (!g_ctx) {
        LOGE("Failed to create llama context");
        unload_locked();
        return JNI_FALSE;
    }

    g_loaded_path = path;
    LOGI("Loaded GGUF model successfully with %d threads", threads);
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_helium314_keyboard_keyboard_SMBoardLlamaBridge_nativeComplete(
    JNIEnv * env,
    jobject /*thiz*/,
    jstring jprompt,
    jint jmaxTokens
) {
    if (!jprompt) return env->NewStringUTF("");
    const char * cprompt = env->GetStringUTFChars(jprompt, nullptr);
    std::string prompt(cprompt ? cprompt : "");
    env->ReleaseStringUTFChars(jprompt, cprompt);

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_ctx || prompt.empty()) {
        return env->NewStringUTF("");
    }

    clear_kv_cache(g_ctx);

    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    int n_prompt = -llama_tokenize(vocab, prompt.c_str(), (int32_t)prompt.size(), nullptr, 0, true, true);
    if (n_prompt <= 0 || n_prompt > 420) {
        return env->NewStringUTF("");
    }

    std::vector<llama_token> tokens((size_t)n_prompt);
    if (llama_tokenize(vocab, prompt.c_str(), (int32_t)prompt.size(), tokens.data(), (int32_t)tokens.size(), true, true) < 0) {
        return env->NewStringUTF("");
    }

    llama_batch batch = llama_batch_get_one(tokens.data(), (int32_t)tokens.size());
    if (llama_decode(g_ctx, batch) != 0) {
        LOGE("llama_decode failed on prompt");
        return env->NewStringUTF("");
    }

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_greedy());

    int max_gen = std::max(16, std::min((int)jmaxTokens, 500 - n_prompt));
    std::string output;
    output.reserve((size_t)max_gen * 4);
    char piece_buf[256];

    for (int i = 0; i < max_gen; ++i) {
        llama_token new_id = llama_sampler_sample(smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, new_id)) {
            break;
        }
        int n = llama_token_to_piece(vocab, new_id, piece_buf, sizeof(piece_buf), 0, true);
        if (n > 0) {
            output.append(piece_buf, (size_t)n);
            if (output.find("<end_of_turn>") != std::string::npos) {
                break;
            }
        }
        llama_batch next_batch = llama_batch_get_one(&new_id, 1);
        if (llama_decode(g_ctx, next_batch) != 0) {
            break;
        }
    }

    llama_sampler_free(smpl);
    clear_kv_cache(g_ctx);

    auto pos = output.find("<end_of_turn>");
    if (pos != std::string::npos) {
        output.erase(pos);
    }
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_helium314_keyboard_keyboard_SMBoardLlamaBridge_nativeUnload(
    JNIEnv * /*env*/,
    jobject /*thiz*/
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();
    LOGI("Unloaded GGUF model from RAM");
}
