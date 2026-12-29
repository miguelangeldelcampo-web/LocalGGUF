#include <jni.h>
#include <android/log.h>
#include "llama.h"
#include "generation_guard.h"
#include "session_context.h"
#include <algorithm>
#include <atomic>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>

namespace {
constexpr char TAG[] = "LocalGGUF";
std::once_flag init_flag;
std::atomic<bool> cancelled{false};
llama_model * model = nullptr; // access exclusively on one Java worker

void init() {
    std::call_once(init_flag, [] {
        llama_log_set([](ggml_log_level level, const char * text, void *) {
            if (level == GGML_LOG_LEVEL_ERROR || level == GGML_LOG_LEVEL_WARN)
                __android_log_write(level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_WARN, TAG, text);
        }, nullptr);
        llama_backend_init();
    });
}
void unload() {
    if (model) { llama_model_free(model); model = nullptr; }
}
void fail(JNIEnv * env, const char * message) {
    if (env->ExceptionCheck()) return;
    jclass type = env->FindClass("java/lang/IllegalStateException");
    if (type) env->ThrowNew(type, message);
}
std::string bytes(JNIEnv * env, jbyteArray array) {
    if (!array) throw std::runtime_error("Datos nulos.");
    std::string result(static_cast<size_t>(env->GetArrayLength(array)), '\0');
    if (!result.empty()) env->GetByteArrayRegion(array, 0, static_cast<jsize>(result.size()),
                                                reinterpret_cast<jbyte *>(result.data()));
    if (env->ExceptionCheck()) throw std::runtime_error("No se pudieron leer datos.");
    return result;
}
std::string ascii(JNIEnv * env, jstring value) {
    if (!value) throw std::runtime_error("Parametro nulo.");
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) throw std::runtime_error("No se pudo leer parametro.");
    std::string s(chars);
    env->ReleaseStringUTFChars(value, chars);
    return s;
}
std::vector<llama_token> tokens_for(const llama_vocab * vocab, const std::string & text, bool special = true) {
    if (text.size() > 2 * 1024 * 1024) throw std::runtime_error("Conversacion demasiado extensa.");
    int size = llama_tokenize(vocab, text.data(), static_cast<int>(text.size()), nullptr, 0, true, special);
    if (size >= 0) throw std::runtime_error("No se pudo tokenizar la conversacion.");
    std::vector<llama_token> tokens(static_cast<size_t>(-size));
    int actual = llama_tokenize(vocab, text.data(), static_cast<int>(text.size()), tokens.data(), static_cast<int>(tokens.size()), true, special);
    if (actual <= 0) throw std::runtime_error("Prompt vacio o invalido.");
    tokens.resize(static_cast<size_t>(actual));
    return tokens;
}
std::string model_architecture() {
    char value[128] = {};
    if (llama_model_meta_val_str(model, "general.architecture", value, sizeof(value)) < 0) return {};
    return value;
}
std::string format(const char * tmpl, const std::vector<std::string> & roles,
                   const std::vector<std::string> & contents, size_t offset) {
    std::vector<llama_chat_message> msgs;
    for (size_t i = offset; i < roles.size(); ++i) msgs.push_back({roles[i].c_str(), contents[i].c_str()});
    int needed = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), true, nullptr, 0);
    if (needed <= 0) throw std::runtime_error("Plantilla de chat incompatible. Elegi una plantilla manual en Ajustes.");
    std::vector<char> buffer(static_cast<size_t>(needed) + 1, '\0');
    int written = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), true, buffer.data(), static_cast<int>(buffer.size()));
    if (written <= 0 || written > needed) throw std::runtime_error("No se pudo formatear la conversacion.");
    return std::string(buffer.data(), static_cast<size_t>(written));
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_ar_com_migue_localgguf_NativeEngine_load(JNIEnv * env, jclass, jbyteArray path) {
    try {
        init();
        unload();
        auto name = bytes(env, path);
        if (name.empty() || name.find('\0') != std::string::npos) throw std::runtime_error("Ruta invalida.");
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        params.use_mmap = true;
        params.use_mlock = false;
        model = llama_model_load_from_file(name.c_str(), params);
        if (!model) throw std::runtime_error("No se pudo cargar el GGUF. Verifica arquitectura, archivo completo y RAM disponible.");
        if (llama_model_has_encoder(model)) {
            unload();
            throw std::runtime_error("Este modelo encoder-decoder no esta soportado.");
        }
        char desc[128];
        snprintf(desc, sizeof(desc), "%.2fB parametros | contexto max. %d",
                 static_cast<double>(llama_model_n_params(model)) / 1e9, llama_model_n_ctx_train(model));
        return env->NewStringUTF(desc);
    } catch (const std::exception & e) {
        unload();
        fail(env, e.what());
        return nullptr;
    } catch (...) {
        unload(); fail(env, "Error nativo cargando el modelo."); return nullptr;
    }
}
extern "C" JNIEXPORT void JNICALL
Java_ar_com_migue_localgguf_NativeEngine_unload(JNIEnv *, jclass) { unload(); }
extern "C" JNIEXPORT void JNICALL
Java_ar_com_migue_localgguf_NativeEngine_resetCancel(JNIEnv *, jclass) { cancelled.store(false); }
extern "C" JNIEXPORT void JNICALL
Java_ar_com_migue_localgguf_NativeEngine_cancel(JNIEnv *, jclass) { cancelled.store(true); }

extern "C" JNIEXPORT jint JNICALL
Java_ar_com_migue_localgguf_NativeEngine_generate(JNIEnv * env, jclass, jobjectArray jroles,
        jobjectArray jmessages, jstring jtemplate, jint context, jint maxTokens, jint threads,
        jfloat temperature, jobject listener) {
    try {
        if (!model) throw std::runtime_error("Carga un modelo primero.");
        if (cancelled.load()) return 1;
        int count = env->GetArrayLength(jroles);
        if (count <= 0 || count != env->GetArrayLength(jmessages) || count > 201 || !listener)
            throw std::runtime_error("Conversacion invalida.");
        std::vector<std::string> roles, contents;
        for (int i = 0; i < count; ++i) {
            auto role = static_cast<jstring>(env->GetObjectArrayElement(jroles, i));
            auto content = static_cast<jbyteArray>(env->GetObjectArrayElement(jmessages, i));
            roles.push_back(ascii(env, role));
            contents.push_back(bytes(env, content));
            env->DeleteLocalRef(role); env->DeleteLocalRef(content);
            if (roles.back() != (i % 2 == 0 ? "user" : "assistant"))
                throw std::runtime_error("El historial no es alternante.");
        }
        if (roles.back() != "user") throw std::runtime_error("Falta el ultimo mensaje.");
        auto chosen = ascii(env, jtemplate);
        const char * embedded = llama_model_chat_template(model, nullptr);
        const std::string architecture = model_architecture();
        const std::string selected = localgguf::choose_template(architecture, embedded ? embedded : "", chosen);
        const char * tmpl = selected.c_str();
        if (selected.empty()) throw std::runtime_error("Modelo sin plantilla. Elegi una plantilla manual en Ajustes.");
        int train = llama_model_n_ctx_train(model);
        int requested = std::clamp(static_cast<int>(context), 512, 4096);
        if (train > 0) requested = std::min(requested, train);
        maxTokens = std::clamp(static_cast<int>(maxTokens), 1, std::max(1, requested / 2));
        auto cp = llama_context_default_params();
        cp.n_ctx = requested;
        cp.n_batch = std::min(128, requested);
        cp.n_ubatch = cp.n_batch;
        cp.n_threads = std::clamp(static_cast<int>(threads), 1, 8);
        cp.n_threads_batch = cp.n_threads;
        cp.offload_kqv = false;
        cp.abort_callback = [](void *) -> bool { return cancelled.load(); };
        cp.abort_callback_data = nullptr;
        const auto * vocab = llama_model_get_vocab(model);
        auto packed = localgguf::pack_session<std::vector<llama_token>>(
            std::move(roles), std::move(contents), requested, maxTokens,
            [&](const auto &r, const auto &c, size_t offset) {
                if (cancelled.load()) throw std::runtime_error("Generacion cancelada.");
                return tokens_for(vocab, format(tmpl, r, c, offset));
            });
        if (cancelled.load()) return 1;
        auto prompt = std::move(packed.prompt);
        maxTokens = packed.output_budget;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model, cp), llama_free);
        if (!ctx) throw std::runtime_error("RAM insuficiente para el contexto. Proba 512 tokens.");
        if (prompt.size() + static_cast<size_t>(maxTokens) > llama_n_ctx(ctx.get()))
            throw std::runtime_error("Contexto real insuficiente.");
        // Feed chunks so large prompts do not exceed n_batch.
        for (size_t i = 0; i < prompt.size();) {
            if (cancelled.load()) return 1;
            int n = static_cast<int>(std::min(static_cast<size_t>(cp.n_batch), prompt.size() - i));
            int rc = llama_decode(ctx.get(), llama_batch_get_one(prompt.data() + i, n));
            if (cancelled.load()) return 1;
            if (rc != 0) throw std::runtime_error("Error evaluando el prompt. Reduce contexto o usa un modelo menor.");
            i += static_cast<size_t>(n);
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
                llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
        if (!sampler) throw std::runtime_error("No se pudo iniciar el sampler.");
        // Penalties apply to recent generated tokens, including greedy mode.
        llama_sampler_chain_add(sampler.get(), llama_sampler_init_penalties(96, 1.15f, 0.05f, 0.0f));
        if (temperature <= 0.001f) {
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_greedy());
        } else {
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_k(40));
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_top_p(0.9f, 1));
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_temp(std::clamp(temperature, 0.01f, 2.f)));
            llama_sampler_chain_add(sampler.get(), llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
        }
        jclass cls = env->GetObjectClass(listener);
        jmethodID callback = env->GetMethodID(cls, "onToken", "([B)V");
        env->DeleteLocalRef(cls);
        if (!callback || env->ExceptionCheck()) throw std::runtime_error("Callback no disponible.");
        localgguf::TurnGuard turn_guard;
        localgguf::LoopGuard loop_guard;
        bool interrupted = false;
        auto emit = [&](const std::string &text) -> bool {
            if (text.empty()) return true;
            jbyteArray arr = env->NewByteArray(static_cast<jsize>(text.size()));
            if (!arr) return false;
            env->SetByteArrayRegion(arr, 0, static_cast<jsize>(text.size()),
                                    reinterpret_cast<const jbyte *>(text.data()));
            env->CallVoidMethod(listener, callback, arr);
            env->DeleteLocalRef(arr);
            return !env->ExceptionCheck();
        };
        for (int i = 0; i < maxTokens; ++i) {
            if (cancelled.load()) return 1;
            llama_token token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) break;
            if (loop_guard.repeats(token)) { interrupted = true; break; }
            std::vector<char> piece(256);
            // Inspect hidden special tokens as well as displayed pieces, to catch
            // turn markers that a particular GGUF does not classify as EOS.
            auto to_piece = [&](bool special) {
                int n = llama_token_to_piece(vocab, token, piece.data(), static_cast<int>(piece.size()), 0, special);
                if (n < 0) {
                    piece.resize(static_cast<size_t>(-n));
                    n = llama_token_to_piece(vocab, token, piece.data(), static_cast<int>(piece.size()), 0, special);
                }
                if (n < 0) throw std::runtime_error("Error convirtiendo token a texto.");
                return n;
            };
            int n = to_piece(false);
            if (n == 0) {
                n = to_piece(true);
                // Other hidden special tokens must remain hidden.
                if (!localgguf::has_marker(std::string_view(piece.data(), static_cast<size_t>(n)))) n = 0;
            }
            if (n > 0 && !emit(turn_guard.feed(std::string_view(piece.data(), static_cast<size_t>(n))))) return -1;
            if (turn_guard.stopped()) { interrupted = turn_guard.interrupted(); break; }
            if (cancelled.load()) return 1;
            if (i + 1 == maxTokens) break;
            int rc = llama_decode(ctx.get(), llama_batch_get_one(&token, 1));
            if (cancelled.load()) return 1;
            if (rc != 0) throw std::runtime_error("La generacion se interrumpio por un error del motor.");
        }
        if (cancelled.load()) return 1;
        if (!emit(turn_guard.finish())) return -1;
        return interrupted ? 3 : (packed.adjusted ? 2 : 0);
    } catch (const std::exception & e) {
        if (cancelled.load() && !env->ExceptionCheck()) return 1;
        fail(env, e.what()); return -1;
    } catch (...) {
        fail(env, "Error nativo durante la generacion."); return -1;
    }
}
