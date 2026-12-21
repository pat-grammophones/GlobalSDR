import Foundation
import SwiftUI

@MainActor
final class ReceiverStore: ObservableObject {
    @Published var receivers: [Receiver] = []
    @Published var searchText = ""

    var filteredReceivers: [Receiver] {
        guard !searchText.isEmpty else {
            return receivers
        }

        return receivers.filter {
            $0.name.localizedCaseInsensitiveContains(searchText) ||
            $0.location.localizedCaseInsensitiveContains(searchText)
        }
    }

    func toggleFavourite(for receiver: Receiver) {
        guard let index = receivers.firstIndex(where: { $0.id == receiver.id }) else {
            return
        }

        receivers[index].isFavourite.toggle()
    }

    func addReceiver(_ receiver: Receiver) {
        receivers.append(receiver)
    }

    func removeReceiver(_ receiver: Receiver) {
        receivers.removeAll { $0.id == receiver.id }
    }
}
