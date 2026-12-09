import SwiftUI
import UIKit

/// Thu nhỏ ảnh (cạnh dài ≤ 1280px), đúng chiều, nền trắng, nén JPEG → data URI (khớp giới hạn lõi Rust: base64 ≤ 700k).
enum ImageUtil {
    static func encode(_ data: Data) -> String? {
        guard let ui = UIImage(data: data), ui.size.width > 0, ui.size.height > 0 else { return nil }
        let maxSide: CGFloat = 1280
        let scale = min(1, maxSide / max(ui.size.width, ui.size.height))
        let target = CGSize(width: max(1, (ui.size.width * scale).rounded()), height: max(1, (ui.size.height * scale).rounded()))
        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = 1
        fmt.opaque = true
        let img = UIGraphicsImageRenderer(size: target, format: fmt).image { ctx in
            UIColor.white.setFill()
            ctx.fill(CGRect(origin: .zero, size: target))
            ui.draw(in: CGRect(origin: .zero, size: target))
        }
        for q in [0.82, 0.70, 0.58, 0.45, 0.35] as [CGFloat] {
            if let d = img.jpegData(compressionQuality: q) {
                let b64 = d.base64EncodedString()
                if b64.count <= 700_000 { return "data:image/jpeg;base64," + b64 }
            }
        }
        return nil
    }

    /// Ảnh đại diện: cắt vuông giữa, 256×256.
    static func avatar(_ data: Data) -> String? {
        guard let ui = UIImage(data: data), let cg = ui.cgImage else { return nil }
        let w = CGFloat(cg.width), h = CGFloat(cg.height)
        let side = min(w, h)
        guard let cropped = cg.cropping(to: CGRect(x: (w - side) / 2, y: (h - side) / 2, width: side, height: side)) else { return nil }
        let sq = UIImage(cgImage: cropped, scale: 1, orientation: ui.imageOrientation)
        let target = CGSize(width: 256, height: 256)
        let fmt = UIGraphicsImageRendererFormat()
        fmt.scale = 1
        fmt.opaque = true
        let img = UIGraphicsImageRenderer(size: target, format: fmt).image { _ in sq.draw(in: CGRect(origin: .zero, size: target)) }
        guard let d = img.jpegData(compressionQuality: 0.85) else { return nil }
        return "data:image/jpeg;base64," + d.base64EncodedString()
    }

    static func decode(_ uri: String) -> UIImage? {
        guard let r = uri.range(of: "base64,"), let d = Data(base64Encoded: String(uri[r.upperBound...])) else { return nil }
        return UIImage(data: d)
    }

    /// "/image/x.jpg" → https://máy-chủ/image/x.jpg ; chỉ cho phép máy chủ GynixA.I và Pollinations (giống Android).
    static func resolve(_ u: String) -> URL? {
        let s = u.trimmed
        var abs = s
        if s.hasPrefix("/") && !s.hasPrefix("//") { abs = SERVER + s }
        else if !s.hasPrefix("https://") { return nil }
        guard let url = URL(string: abs), let host = url.host?.lowercased(), let sh = URL(string: SERVER)?.host?.lowercased() else { return nil }
        let ok = host == sh || host.hasSuffix("." + sh) || host == "image.pollinations.ai" || host == "gen.pollinations.ai"
        return ok ? url : nil
    }
}

/// Ảnh từ data URI hoặc đường dẫn máy chủ.
struct PicView: View {
    let src: String
    var size: CGFloat = 120
    var round = false

    var body: some View {
        Group {
            if src.hasPrefix("data:"), let ui = ImageUtil.decode(src) {
                Image(uiImage: ui).resizable().scaledToFill()
            } else if let url = ImageUtil.resolve(src) {
                AsyncImage(url: url) { ph in
                    switch ph {
                    case .success(let im): im.resizable().scaledToFill()
                    case .failure: Image(systemName: "photo").foregroundColor(.gray)
                    default: ProgressView()
                    }
                }
            } else {
                Image(systemName: "photo").foregroundColor(.gray)
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: round ? size / 2 : 10))
    }
}

/// Xem ảnh lớn (chạm vào ảnh để mở).
struct Lightbox: View {
    let src: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Color.black.ignoresSafeArea()
            Group {
                if src.hasPrefix("data:"), let ui = ImageUtil.decode(src) {
                    Image(uiImage: ui).resizable().scaledToFit()
                } else if let url = ImageUtil.resolve(src) {
                    AsyncImage(url: url) { ph in
                        if let im = ph.image { im.resizable().scaledToFit() } else { ProgressView().tint(.white) }
                    }
                }
            }
            Button { dismiss() } label: {
                Image(systemName: "xmark.circle.fill").font(.system(size: 30)).foregroundColor(.white.opacity(0.85)).padding(16)
            }
        }
    }
}

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: items, applicationActivities: nil) }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}

struct ShareItem: Identifiable { let id = UUID(); let text: String }
