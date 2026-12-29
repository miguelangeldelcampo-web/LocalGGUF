#pragma once
#include <algorithm>
#include <cctype>
#include <string>
#include <string_view>
#include <vector>

namespace localgguf {
// Stop at a turn boundary, even if its marker is emitted over several tokens.
// A stray opening assistant marker at the beginning can be ignored once or twice.
struct Marker {
    std::string_view text;
    bool opening;
    bool normal_end;
};
inline constexpr Marker markers[] = {
    {"<|start_header_id|>assistant<|end_header_id|>\n\n", true, false},
    {"<start_of_turn>model\n", true, false},
    {"<|im_start|>assistant\n", true, false},
    {"<|assistant|>", true, false},
    {"[INST]", true, false}, {"[/INST]", true, false},
    {"<bos>", true, false}, {"<s>", true, false},
    {"<end_of_turn>", false, true},
    {"<|im_end|>", false, true},
    {"<|eot_id|>", false, true},
    {"<|end_of_text|>", false, true},
    {"<|endoftext|>", false, true},
    {"<|end|>", false, true}, {"</s>", false, true}, {"<eos>", false, true},
    {"<start_of_turn>", false, false}, {"<|im_start|>", false, false},
    {"<|start_header_id|>", false, false}, {"<|end_header_id|>", false, false},
    {"<|user|>", false, false}, {"<|system|>", false, false},
};
inline bool has_marker(std::string_view text) {
    for (auto m : markers) if (text.find(m.text) != std::string_view::npos) return true;
    return false;
}
inline bool is_standard_gemma(std::string_view architecture, std::string_view embedded) {
    return architecture.substr(0, 5) == "gemma" &&
        (embedded.empty() || embedded.find("<start_of_turn>") != std::string_view::npos ||
         embedded == "gemma");
}
inline std::string choose_template(std::string_view architecture, std::string_view embedded,
                                  std::string_view chosen) {
    // Stock Gemma instruct models must not receive an incompatible Llama/Mistral prompt.
    // Respect a custom fine-tuned model's own non-Gemma template, if supplied.
    if (is_standard_gemma(architecture, embedded)) return "gemma";
    return std::string(chosen == "auto" ? embedded : chosen);
}
class TurnGuard {
    std::string pending_;
    bool has_text_ = false;
    int opening_count_ = 0;
    bool stopped_ = false;
    bool interrupted_ = false;

    void append_visible(std::string &out, std::string_view text) {
        out.append(text);
        for (unsigned char c : text) if (!std::isspace(c)) has_text_ = true;
    }
public:
    bool stopped() const { return stopped_; }
    bool interrupted() const { return interrupted_; }
    std::string feed(std::string_view piece) {
        std::string out;
        if (stopped_) return out;
        pending_.append(piece);
        while (!pending_.empty()) {
            size_t pos = std::string::npos;
            const Marker *match = nullptr;
            for (const auto &m : markers) {
                size_t at = pending_.find(m.text);
                if (at < pos || (match && at == pos && m.text.size() > match->text.size())) {
                    pos = at;
                    match = &m;
                }
            }
            if (match) {
                // A shorter complete marker may be the beginning of a longer opening header.
                // Wait for the remainder instead of prematurely stopping on its prefix.
                bool can_extend = false;
                std::string_view remaining(pending_.data() + pos, pending_.size() - pos);
                if (!has_text_) {
                    for (const auto &m : markers) {
                        if (m.opening && remaining.size() < m.text.size() &&
                            m.text.substr(0, remaining.size()) == remaining) {
                            can_extend = true; break;
                        }
                    }
                }
                append_visible(out, std::string_view(pending_).substr(0, pos));
                if (can_extend && !has_text_) {
                    pending_.erase(0, pos);
                    return out;
                }
                if (!has_text_ && match->opening && opening_count_ < 2) {
                    ++opening_count_;
                    pending_.erase(0, pos + match->text.size());
                    continue;
                }
                stopped_ = true;
                interrupted_ = !match->normal_end;
                pending_.clear();
                return out;
            }
            // Hold only a suffix that could be part of a still-incomplete marker.
            size_t hold = 0;
            for (auto m : markers) {
                size_t limit = std::min(pending_.size(), m.text.size() - 1);
                for (size_t n = limit; n > hold; --n) {
                    if (std::string_view(pending_).substr(pending_.size() - n) ==
                        m.text.substr(0, n)) { hold = n; break; }
                }
            }
            append_visible(out, std::string_view(pending_).substr(0, pending_.size() - hold));
            pending_.erase(0, pending_.size() - hold);
            break;
        }
        return out;
    }
    std::string finish() {
        if (stopped_) return {};
        // Preserve an isolated bracket/angle at the output limit, but not a partial control marker.
        std::string result = pending_.size() <= 1 ? pending_ : "";
        pending_.clear();
        return result;
    }
};

// Conservative fallback for exact cyclic token sequences, not merely repeated words.
// Limit history to 96 tokens; normal formatting and consecutive punctuation are tolerated.
class LoopGuard {
    std::vector<int> tail_;
public:
    bool repeats(int token) {
        tail_.push_back(token);
        if (tail_.size() > 96) tail_.erase(tail_.begin());
        size_t size = tail_.size();
        for (size_t period = 1; period <= 24; ++period) {
            size_t copies = period == 1 ? 8 : 3;
            if (size < period * copies) continue;
            size_t start = size - period * copies;
            if (period > 1) {
                bool varied = false;
                for (size_t j = 1; j < period; ++j)
                    if (tail_[start + j] != tail_[start]) { varied = true; break; }
                if (!varied) continue; // identical-token runs use the more tolerant period-1 threshold
            }
            bool same = true;
            for (size_t i = start + period; i < size; ++i) {
                if (tail_[i] != tail_[i - period]) { same = false; break; }
            }
            if (same) return true;
        }
        return false;
    }
};
}
