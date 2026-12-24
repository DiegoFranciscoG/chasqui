import ChasquiUi
import SwiftUI

@main
struct ChasquiApp: App {
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            ZStack {
                ComposeScreen().ignoresSafeArea()
                // Tapa la ficha en la lista de apps recientes.
                if phase != .active {
                    Color(uiColor: .systemBackground).ignoresSafeArea()
                }
            }
        }
    }
}

private struct ComposeScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
