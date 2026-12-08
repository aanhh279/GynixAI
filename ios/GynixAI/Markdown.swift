import SwiftUI
import UIKit

private struct Part { let code: Bool; let text: String; let lang: String }

private func splitParts(_ text: String) -> [Part] {
    var out: [Part] = []
    var cur: [String] = []
    var inCode = false
    var lang = ""
    for line in text.components(separatedBy: "\n") {
        let t = line.trimmingCharacters(in: .whitespaces)
        if t.hasPrefix("```") {
            if inCode {
                out.append(Part(code: true, text: cur.joined(separator: "\n"), lang: lang))
                cur = []; inCode = false
            } else {
                if !cur.isEmpty { out.append(Part(code: false, text: cur.joined(separator: "\n"), lang: "")) }
                cur = []; inCode = true; lang = String(t.dropFirst(3))
            }
        } else { cur.append(line) }
    }
    if !cur.isEmpty || inCode { out.append(Part(code: inCode, text: cur.joined(separator: "\n"), lang: inCode ? lang : "")) }
    return out
}

private func prettyLines(_ s: String) -> String {
    s.components(separatedBy: "\n").map { line -> String in
        let t = line.trimmingCharacters(in: .whitespaces)
        if t.hasPrefix("#") {
            let body = t.drop(while: { $0 == "#" }).trimmingCharacters(in: .whitespaces)
            return body.isEmpty ? line : "**\(body)**"
        }
        if t.hasPrefix("- ") || t.hasPrefix("* ") { return "• " + t.dropFirst(2) }
        return line
    }.joined(separator: "\n")
}

private func attr(_ s: String) -> AttributedString {
    let o = AttributedString.MarkdownParsingOptions(interpretedSyntax: .inlineOnlyPreservingWhitespace)
    return (try? AttributedString(markdown: prettyLines(s), options: o)) ?? AttributedString(s)
}

struct MarkdownView: View {
    let text: String
    let pal: Pal

    var body: some View {
        let parts = splitParts(text)
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(parts.enumerated()), id: \.offset) { _, p in
                if p.code {
                    CodeBlock(code: p.text, lang: p.lang, pal: pal)
                } else if !p.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Text(attr(p.text)).foregroundColor(pal.tx).frame(maxWidth: .infinity, alignment: .leading).textSelection(.enabled)
                }
            }
        }
    }
}

struct CodeBlock: View {
    let code: String
    let lang: String
    let pal: Pal
    @State private var copied = false

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(lang.isEmpty ? "code" : lang).font(.caption).foregroundColor(pal.tx3)
                Spacer()
                Button(copied ? "Đã chép" : "Sao chép") {
                    UIPasteboard.general.string = code
                    copied = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { copied = false }
                }.font(.caption).foregroundColor(pal.acc)
            }
            .padding(.horizontal, 10).padding(.vertical, 6).background(pal.sf3)
            ScrollView(.horizontal, showsIndicators: false) {
                Text(code).font(.system(size: 13, design: .monospaced)).foregroundColor(pal.tx).padding(10).textSelection(.enabled)
            }
        }
        .background(pal.sf2)
        .clipShape(RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(pal.br, lineWidth: 1))
    }
}
