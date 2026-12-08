import SwiftUI

extension Color {
    init(hex: UInt32) {
        self.init(.sRGB, red: Double((hex >> 16) & 0xFF) / 255, green: Double((hex >> 8) & 0xFF) / 255, blue: Double(hex & 0xFF) / 255, opacity: 1)
    }
}

/// Bảng màu lấy từ bản Android/web: Tối (đen + đỏ), Sáng, Hacker.
struct Pal {
    let dark: Bool
    let bg: Color
    let sf: Color
    let sf2: Color
    let sf3: Color
    let br: Color
    let tx: Color
    let tx2: Color
    let tx3: Color
    let userBg: Color
    let acc: Color

    static let darkPal = Pal(dark: true, bg: Color(hex: 0x050304), sf: Color(hex: 0x0D0607), sf2: Color(hex: 0x160A0B), sf3: Color(hex: 0x201010), br: Color(hex: 0x2C1113), tx: Color(hex: 0xFBEEEE), tx2: Color(hex: 0xD9B7B8), tx3: Color(hex: 0x8A6264), userBg: Color(hex: 0x3D1116), acc: Color(hex: 0xFF2D3D))
    static let lightPal = Pal(dark: false, bg: Color(hex: 0xF4F5F7), sf: Color(hex: 0xFFFFFF), sf2: Color(hex: 0xF0F2F6), sf3: Color(hex: 0xE5E8EF), br: Color(hex: 0xDDE2EB), tx: Color(hex: 0x0F1923), tx2: Color(hex: 0x3D4F63), tx3: Color(hex: 0x8495AA), userBg: Color(hex: 0xDBEAFE), acc: Color(hex: 0xFF2D3D))
    static let hackerPal = Pal(dark: true, bg: Color(hex: 0x000000), sf: Color(hex: 0x030803), sf2: Color(hex: 0x060E06), sf3: Color(hex: 0x0B1A0B), br: Color(hex: 0x0D2B0D), tx: Color(hex: 0x00E535), tx2: Color(hex: 0x00B82A), tx3: Color(hex: 0x006018), userBg: Color(hex: 0x041504), acc: Color(hex: 0x00E535))

    static func of(_ key: String) -> Pal {
        switch key { case "light": return lightPal; case "hacker": return hackerPal; default: return darkPal }
    }
}
