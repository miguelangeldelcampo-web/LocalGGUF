#include "generation_guard.h"
#include "llama.h"
#include <cassert>
#include <iostream>
#include <string>
#include <vector>
using namespace localgguf;
int main() {
    const std::string example = "[INST]\n**¡Hola como va toda!**\n[INST]\n**¡Qué onda!**\n[INST]\n**¡Qué onda!**";
    // Reproduce the reported issue, splitting each marker/UTF-8 byte in the worst case.
    for (size_t width = 1; width <= example.size(); ++width) {
        TurnGuard g;
        std::string answer;
        for (size_t i = 0; i < example.size(); i += width) answer += g.feed(example.substr(i, width));
        answer += g.finish();
        assert(g.stopped() && g.interrupted());
        assert(answer == "\n**¡Hola como va toda!**\n");
    }
    for (size_t width = 1; width < 40; ++width) {
        TurnGuard g;
        std::string answer, text = "<start_of_turn>model\n¡Todo bien!<end_of_turn>\n<start_of_turn>user\nOtra pregunta";
        for (size_t i = 0; i < text.size(); i += width) answer += g.feed(text.substr(i, width));
        answer += g.finish();
        assert(g.stopped() && !g.interrupted());
        assert(answer == "¡Todo bien!");
    }
    TurnGuard natural;
    assert(natural.feed("¡Hola! [1] 2 < 3.") + natural.finish() == "¡Hola! [1] 2 < 3.");
    assert(!natural.stopped());
    TurnGuard partial;
    assert(partial.feed("Hola [INS") == "Hola ");
    assert(partial.finish().empty());
    LoopGuard loop;
    for (int i=0; i<8; ++i) assert(!loop.repeats(i%3+1));
    assert(loop.repeats(3));
    LoopGuard unique;
    for (int i=0; i<200; ++i) assert(!unique.repeats(i));
    LoopGuard single;
    for (int i=0; i<7; ++i) assert(!single.repeats(42));
    assert(single.repeats(42));
    assert(choose_template("gemma3", "", "llama2") == "gemma");
    assert(choose_template("gemma3", "{{ '<start_of_turn>' }}", "llama2") == "gemma");
    assert(choose_template("gemma3", "{{ '<|im_start|>' }}", "auto") == "{{ '<|im_start|>' }}");
    assert(choose_template("llama", "", "llama2") == "llama2");
    assert(choose_template("llama", "chatml", "auto") == "chatml");
    // Verify actual llama.cpp formatter with the user's exact prompt and a follow-up.
    llama_chat_message chat[] = {{"user", "que onda como va todo"}, {"assistant", "¡Todo bien!"}, {"user", "Qué hacés?"}};
    int needed = llama_chat_apply_template("gemma", chat, 3, true, nullptr, 0);
    assert(needed > 0);
    std::vector<char> buffer(needed+1);
    int written = llama_chat_apply_template("gemma", chat, 3, true, buffer.data(), buffer.size());
    assert(written == needed);
    assert(std::string(buffer.data(), written) == "<start_of_turn>user\nque onda como va todo<end_of_turn>\n<start_of_turn>model\n¡Todo bien!<end_of_turn>\n<start_of_turn>user\nQué hacés?<end_of_turn>\n<start_of_turn>model\n");
    std::cout << "PASS: Gemma template, marker leakage, UTF-8, exact reported repetition, normal EOS and token loops.\n";
}
