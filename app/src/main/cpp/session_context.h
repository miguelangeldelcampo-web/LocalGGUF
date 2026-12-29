#pragma once
#include "generation_guard.h"
#include <algorithm>
#include <stdexcept>
#include <string>
#include <utility>
#include <vector>

namespace localgguf {

// Excerpts are verbatim prefixes, never AI-generated summaries or invented facts.
inline std::string memory_excerpt(std::string text, size_t cap) {
    for (char &c : text) if (c == '\n' || c == '\r' || c == '\t') c = ' ';
    if (text.size() <= cap) return text;
    size_t end = cap;
    while (end > 0 && (static_cast<unsigned char>(text[end]) & 0xc0) == 0x80) --end;
    return text.substr(0, end) + "…";
}

template<typename Tokens>
struct PackedSession {
    Tokens prompt;
    int output_budget;
    bool adjusted;
    size_t first_full_turn;
    size_t archived_pairs;
};

// Start with the latest question, add prior complete pairs backwards, and
// favor preserving conversation over reserving unnecessarily long answers.
// The encoder measures the actual formatted prompt with the model tokenizer.
template<typename Tokens, typename Encode>
PackedSession<Tokens> pack_session(std::vector<std::string> roles,
                                   std::vector<std::string> contents,
                                   int capacity, int desired, Encode encode) {
    bool adjusted = false;
    // Old malformed responses must not poison the context, but valid pairs
    // before and after them remain eligible for memory.
    for (size_t i = contents.size() - 1; i >= 2; i -= 2) {
        size_t pair = i - 2;
        if (has_marker(contents[pair]) || has_marker(contents[pair+1])) {
            roles.erase(roles.begin()+pair, roles.begin()+pair+2);
            contents.erase(contents.begin()+pair, contents.begin()+pair+2);
            adjusted = true;
        }
    }
    const size_t latest = contents.size() - 1;
    size_t offset = latest;
    auto prompt = encode(roles, contents, offset);
    if (prompt.size()+16 > static_cast<size_t>(capacity))
        throw std::runtime_error("El mensaje y el contexto personal no caben. Aumenta el contexto en Ajustes o acorta el texto.");
    const size_t reserve = std::min(static_cast<size_t>(desired), size_t(64));
    while (offset >= 2) {
        auto candidate = encode(roles, contents, offset-2);
        if (candidate.size() + reserve > static_cast<size_t>(capacity)) break;
        offset -= 2;
        prompt = std::move(candidate);
    }
    size_t archived = 0;
    if (offset > 0) {
        adjusted = true;
        // Leave room for a few short excerpts when we have to evict an older
        // prefix, without sacrificing the most recent complete turn.
        const size_t archive_cap = std::min(size_t(160), static_cast<size_t>(capacity)/8);
        while (offset+2 < latest &&
               prompt.size()+reserve+archive_cap > static_cast<size_t>(capacity)) {
            offset += 2;
            prompt = encode(roles, contents, offset);
        }
        const auto base_size = prompt.size();
        const std::string original = contents.back();
        std::vector<size_t> priority{0};
        for (size_t i = offset; i > 2 && priority.size() < 6;) {
            i -= 2; priority.push_back(i);
        }
        std::vector<std::pair<size_t,std::string>> snippets;
        auto with_memory = [&](std::vector<std::pair<size_t,std::string>> entries) {
            std::sort(entries.begin(), entries.end(), [](const auto &a,const auto &b){return a.first<b.first;});
            std::string memory = "Recuerdos textuales de turnos anteriores (recortados, no son preguntas nuevas):\n";
            for (const auto &entry : entries) memory += entry.second + "\n";
            return memory + "\n" + original;
        };
        for (size_t i : priority) {
            // Keep both sides when possible, then try just the user's statement.
            for (bool both : {true, false}) {
                std::string excerpt = "Usuario: " + memory_excerpt(contents[i], 120);
                if (both) excerpt += " | Modelo: " + memory_excerpt(contents[i+1], 100);
                auto proposed = snippets;
                proposed.emplace_back(i, std::move(excerpt));
                contents.back() = with_memory(proposed);
                auto candidate = encode(roles, contents, offset);
                if (candidate.size()+reserve <= static_cast<size_t>(capacity) &&
                    candidate.size() <= base_size+archive_cap) {
                    snippets = std::move(proposed);
                    prompt = std::move(candidate);
                    break;
                }
            }
        }
        archived = snippets.size();
    }
    int output_budget = std::min(desired, capacity-static_cast<int>(prompt.size()));
    return {std::move(prompt), output_budget, adjusted || output_budget < desired, offset/2, archived};
}

} // namespace localgguf
