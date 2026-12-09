import Foundation

typealias JSON = [String: Any]

extension Dictionary where Key == String, Value == Any {
    func s(_ k: String) -> String {
        if let v = self[k] as? String { return v }
        if let n = self[k] as? NSNumber { return n.stringValue }
        return ""
    }
    func b(_ k: String) -> Bool { (self[k] as? NSNumber)?.boolValue ?? false }
    func d(_ k: String) -> Double { (self[k] as? NSNumber)?.doubleValue ?? Double(s(k)) ?? 0 }
    func o(_ k: String) -> JSON? { self[k] as? JSON }
    func a(_ k: String) -> [JSON] { (self[k] as? [Any])?.compactMap { $0 as? JSON } ?? [] }
}

func jsonString(_ o: Any) -> String {
    guard JSONSerialization.isValidJSONObject(o),
          let d = try? JSONSerialization.data(withJSONObject: o),
          let s = String(data: d, encoding: .utf8) else { return "{}" }
    return s
}

func jsonArray(_ s: String) -> [Any] {
    (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? [Any] ?? []
}

final class StreamBox {
    let onDelta: (String) -> Void
    init(_ f: @escaping (String) -> Void) { onDelta = f }
}

/// Cầu nối tới lõi Rust (libgynix_core.a) — cùng lõi với bản Android.
enum Core {
    private static let fail: JSON = ["ok": false, "code": "internal", "message": "Lỗi nội bộ, thử lại"]

    private static func take(_ p: UnsafeMutablePointer<CChar>?) -> JSON {
        guard let p = p else { return fail }
        defer { gynix_free(p) }
        let s = String(cString: p)
        return (try? JSONSerialization.jsonObject(with: Data(s.utf8))) as? JSON ?? fail
    }

    static func login(_ base: String, _ user: String, _ pass: String) -> JSON {
        take(gynix_login(base, user, pass))
    }
    static func register(_ base: String, _ user: String, _ email: String, _ pass: String, _ confirm: String, _ agree: Bool) -> JSON {
        take(gynix_register(base, user, email, pass, confirm, agree ? 1 : 0))
    }
    static func logout(_ base: String, _ user: String, _ token: String, _ all: Bool) -> JSON {
        take(gynix_logout(base, user, token, all ? 1 : 0))
    }
    static func forgot(_ base: String, _ action: String, _ params: String) -> JSON {
        take(gynix_forgot(base, action, params))
    }
    static func admin(_ base: String, _ user: String, _ token: String, _ action: String, _ params: String) -> JSON {
        take(gynix_admin(base, user, token, action, params))
    }
    static func user(_ base: String, _ user: String, _ token: String, _ action: String, _ params: String = "{}") -> JSON {
        take(gynix_user(base, user, token, action, params))
    }
    static func sessions(_ base: String, _ user: String, _ token: String) -> JSON {
        take(gynix_sessions(base, user, token))
    }
    static func sessionData(_ base: String, _ user: String, _ token: String, _ id: String) -> JSON {
        take(gynix_session_data(base, user, token, id))
    }
    static func saveSession(_ base: String, _ user: String, _ token: String, _ id: String, _ title: String, _ starred: Bool, _ history: String) -> JSON {
        take(gynix_save_session(base, user, token, id, title, starred ? 1 : 0, history))
    }
    static func deleteSession(_ base: String, _ user: String, _ token: String, _ id: String) -> JSON {
        take(gynix_delete_session(base, user, token, id))
    }

    /// Chat stream: `onDelta` được gọi (từ luồng nền) cho từng đoạn chữ; trả JSON kết quả cuối.
    static func chatStream(_ base: String, _ user: String, _ token: String, _ model: String, _ messages: String, onDelta: @escaping (String) -> Void) -> JSON {
        let box = StreamBox(onDelta)
        let ctx = Unmanaged.passRetained(box).toOpaque()
        defer { Unmanaged<StreamBox>.fromOpaque(ctx).release() }
        let cb: gynix_delta_cb = { text, c in
            guard let text = text, let c = c else { return }
            Unmanaged<StreamBox>.fromOpaque(c).takeUnretainedValue().onDelta(String(cString: text))
        }
        return take(gynix_chat_stream(base, user, token, model, messages, cb, ctx))
    }
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}

extension Dictionary where Key == String, Value == Any {
    /// Giống JSONObject.num bên Android: số nguyên có dấu phẩy ngăn cách, số lẻ 1 chữ số.
    func num(_ k: String) -> String {
        let v = d(k)
        if v.truncatingRemainder(dividingBy: 1) == 0 { return fmtInt(Int64(v)) }
        return String(format: "%.1f", v)
    }
}

func fmtInt(_ v: Int64) -> String {
    let f = NumberFormatter()
    f.numberStyle = .decimal
    f.groupingSeparator = ","
    f.usesGroupingSeparator = true
    return f.string(from: NSNumber(value: v)) ?? String(v)
}

func vnd(_ v: Double) -> String { fmtInt(Int64(v)) + "đ" }
