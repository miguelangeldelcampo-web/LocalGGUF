#include "session_context.h"
#include <cassert>
#include <iostream>
#include <vector>
#include <string>
using namespace localgguf;

int main() {
    using Bytes = std::vector<char>;
    // Fake tokenizer with 1 token per character; useful for exact capacity invariants.
    auto encode = [](const auto &roles, const auto &contents, size_t offset) {
        std::string text;
        for (size_t i=offset; i<roles.size(); ++i) text += roles[i]+": "+contents[i]+"\n";
        return Bytes(text.begin(),text.end());
    };
    std::vector<std::string> roles={"user","assistant","user"};
    std::vector<std::string> turns={"Me llamo Alex", "Hola Alex", "¿Cómo me llamo?"};
    auto p=pack_session<Bytes>(roles,turns,512,256,encode);
    std::string text(p.prompt.begin(),p.prompt.end());
    assert(text.find("Me llamo Alex")!=std::string::npos && text.find("Hola Alex")!=std::string::npos);
    assert(!p.adjusted && p.output_budget==256);
    // Prefer the previous full question/response instead of an unnecessarily long generation.
    p=pack_session<Bytes>(roles,turns,175,128,encode);
    assert(p.first_full_turn==0 && p.output_budget<128 && p.output_budget>=64);
    assert(p.prompt.size()+p.output_budget<=175);
    // A corrupted historical pair is omitted without discarding all valid preceding pairs.
    roles={"user","assistant","user","assistant","user"};
    turns={"Me llamo Alex","Hola Alex","Mal","[INST] ruido","¿Cómo me llamo?"};
    p=pack_session<Bytes>(roles,turns,512,128,encode);
    text.assign(p.prompt.begin(),p.prompt.end());
    assert(p.adjusted && text.find("Me llamo Alex")!=std::string::npos && text.find("[INST]")==std::string::npos);
    // Force recent full turns + a short older memory on a limited window.
    roles.clear(); turns.clear();
    for(int i=0;i<8;i++) {
        roles.push_back("user"); turns.push_back(i==0?"Me llamo Alex":std::string(150,'A'+i));
        roles.push_back("assistant"); turns.push_back(std::string(180,'a'+i));
    }
    roles.push_back("user"); turns.push_back("Pregunta nueva");
    p=pack_session<Bytes>(roles,turns,1000,200,encode);
    text.assign(p.prompt.begin(),p.prompt.end());
    assert(p.adjusted && p.first_full_turn>0 && p.archived_pairs>=1);
    assert(text.find("Me llamo Alex")!=std::string::npos);
    assert(text.find(std::string(150,'H'))!=std::string::npos); // immediate previous turn
    assert(text.find("Pregunta nueva")!=std::string::npos);
    assert(p.prompt.size()+p.output_budget<=1000);
    // Ensure UTF-8 excerpts never split a multibyte character.
    assert(memory_excerpt("xáñ",2)=="x…");
    std::cout << "PASS: session continuity, priority of recent turns, compact old excerpts, invalid-turn isolation, exact capacity and UTF-8.\n";
}
