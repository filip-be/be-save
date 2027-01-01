// The native half of LlamaModel.kt. A C++ exception must not leave it, because that would end the app.

#include <jni.h>
#include <llama.h>

#include <algorithm>
#include <memory>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>

#ifdef __aarch64__
#include <asm/hwcap.h>
#include <sys/auxv.h>
#endif

namespace {

/** The model was not trained with more. One this long takes 370 MB of memory while it is answered. */
constexpr size_t MAX_TOKENS = 8192;

/** A question up to this long is read at once, as when the model was measured. */
constexpr size_t AT_ONCE = 1024;

/** A longer one is read in steps of this size, which takes far less memory and no more time. */
constexpr uint32_t STEP = 256;

/** Pixel 8 and 9 have at least four fast cores. The slow ones would only hold them up. */
constexpr unsigned MAX_THREADS = 4;

using Tokens = std::vector<llama_token>;

void check(bool condition, const char * otherwise) {
    if (!condition) throw std::runtime_error(otherwise);
}

/** Runs the work and turns what it throws into a Kotlin exception. */
template <typename Work>
auto or_throw(JNIEnv * env, Work work) -> decltype(work()) {
    const char * type = "java/io/IOException";
    std::string message;
    try {
        return work();
    } catch (const std::invalid_argument & e) {
        type = "java/lang/IllegalArgumentException";
        message = e.what();
    } catch (const std::exception & e) {
        message = e.what();
    } catch (...) {
        message = "llama.cpp failed";
    }
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass(type), message.c_str());
    return {};
}

/** Takes UTF-8 bytes, because JNI's own strings write emojis in a way that llama.cpp cannot read. */
std::string text_of(JNIEnv * env, jbyteArray bytes) {
    std::string text(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, text.size(), reinterpret_cast<jbyte *>(text.data()));
    return text;
}

std::vector<std::string> texts_of(JNIEnv * env, jobjectArray array) {
    std::vector<std::string> texts;
    for (jsize i = 0; i < env->GetArrayLength(array); i++) {
        const auto bytes = static_cast<jbyteArray>(env->GetObjectArrayElement(array, i));
        texts.push_back(text_of(env, bytes));
        env->DeleteLocalRef(bytes);
    }
    return texts;
}

Tokens tokenize(const llama_vocab * vocab, const std::string & text, bool markup) {
    const int size = -llama_tokenize(vocab, text.data(), text.size(), nullptr, 0, false, markup);
    check(size >= 0, "The text cannot be tokenized");
    Tokens tokens(size);
    llama_tokenize(vocab, text.data(), text.size(), tokens.data(), size, false, markup);
    return tokens;
}

/** The one token that the code of an option adds to the text before it. */
llama_token answer(const llama_vocab * vocab, const std::string & before, const std::string & code) {
    Tokens expected = tokenize(vocab, before, false);
    const Tokens tokens = tokenize(vocab, before + code, false);
    check(!tokens.empty(), "An answer has no token");
    expected.push_back(tokens.back());
    check(tokens == expected, "An answer is not one token in this model");
    return tokens.back();
}

/** The logits of the token that follows. The context lives only for one question, so nothing of it stays in memory. */
std::vector<float> logits_after(llama_model * model, const Tokens & tokens) {
    auto params = llama_context_default_params();
    params.n_ctx = params.n_batch = params.n_ubatch = tokens.size();
    if (tokens.size() > AT_ONCE) params.n_ubatch = STEP;
    params.n_outputs_max = 1;
    // The model was measured without it, and it moves the probabilities by up to 0.07.
    params.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_DISABLED;
    params.n_threads = params.n_threads_batch = std::clamp(std::thread::hardware_concurrency(), 1u, MAX_THREADS);
    const std::unique_ptr<llama_context, decltype(&llama_free)> context(llama_init_from_model(model, params), llama_free);
    check(context != nullptr, "There is not enough memory for the question");

    const std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)> batch(
        llama_batch_ext_init(context.get()), llama_batch_ext_free);
    for (llama_pos position = 0; position < static_cast<llama_pos>(tokens.size()); position++) {
        const int index = llama_batch_ext_add_token(batch.get(), 0, tokens[position]);
        check(index >= 0 && llama_batch_ext_set_pos(batch.get(), index, &position), "The model does not take the question");
    }
    llama_batch_ext_set_output_logits(batch.get(), tokens.size() - 1, true);
    check(llama_process(context.get(), LLAMA_PROCESS_TYPE_DECODE, batch.get()) == 0, "The model could not answer");

    const float * logits = llama_get_logits_ith(context.get(), -1);
    check(logits != nullptr, "The model gave no scores");
    return {logits, logits + llama_vocab_n_tokens(llama_model_get_vocab(model))};
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_filipbe_besave_banks_suggesting_LlamaModel_load(JNIEnv * env, jobject, jbyteArray path) {
    return or_throw(env, [&]() -> jlong {
#ifdef __aarch64__
        check(getauxval(AT_HWCAP2) & HWCAP2_I8MM, "The processor of this phone is too old for the model");
#endif
        llama_model * model = llama_model_load_from_file(text_of(env, path).c_str(), llama_model_default_params());
        check(model != nullptr, "The file is missing or is not a model");
        return reinterpret_cast<jlong>(model);
    });
}

/** The parts alternate between markup and text. Only in markup does something like <|im_end|> have a meaning. */
extern "C" JNIEXPORT jfloatArray JNICALL
Java_io_github_filipbe_besave_banks_suggesting_LlamaModel_score(
        JNIEnv * env, jobject, jlong handle, jobjectArray parts, jobjectArray codes) {
    return or_throw(env, [&]() -> jfloatArray {
        auto * model = reinterpret_cast<llama_model *>(handle);
        const llama_vocab * vocab = llama_model_get_vocab(model);

        Tokens prompt;
        const std::vector<std::string> texts = texts_of(env, parts);
        for (size_t i = 0; i < texts.size(); i++) {
            const Tokens tokens = tokenize(vocab, texts[i], i % 2 == 0);
            prompt.insert(prompt.end(), tokens.begin(), tokens.end());
        }
        if (prompt.size() > MAX_TOKENS) throw std::invalid_argument("The question is too long for the model");

        Tokens answers;
        for (const std::string & code : texts_of(env, codes)) answers.push_back(answer(vocab, texts.back(), code));

        const std::vector<float> logits = logits_after(model, prompt);
        std::vector<float> scores;
        for (const llama_token token : answers) scores.push_back(logits[token]);

        const jfloatArray result = env->NewFloatArray(scores.size());
        if (result != nullptr) env->SetFloatArrayRegion(result, 0, scores.size(), scores.data());
        return result;
    });
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_filipbe_besave_banks_suggesting_LlamaModel_free(JNIEnv *, jobject, jlong handle) {
    llama_model_free(reinterpret_cast<llama_model *>(handle));
}
