import SwiftUI

@main
struct GynixApp: App {
    @StateObject private var vm = AppModel()
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(vm)
                .preferredColorScheme(vm.pal.dark ? .dark : .light)
                .onChange(of: phase) { p in
                    vm.appActive = (p == .active)
                    if p == .active { vm.checkSession(); Task { await vm.checkUpdate() } }
                }
                .task { await vm.activate() }
        }
    }
}
