import SwiftUI

struct ReceiverListView: View {
    @StateObject private var store = ReceiverStore()

    var body: some View {
        NavigationStack {
            List {
                ForEach(store.filteredReceivers) { receiver in
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(receiver.name)
                                .font(.headline)

                            Text(receiver.location)
                                .font(.caption)
                                .foregroundStyle(.secondary)

                            Text(receiver.type.rawValue)
                                .font(.caption2)
                                .foregroundStyle(.blue)
                        }

                        Spacer()

                        Button {
                            store.toggleFavourite(for: receiver)
                        } label: {
                            Image(systemName: receiver.isFavourite ? "star.fill" : "star")
                                .foregroundStyle(.yellow)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(.vertical, 4)
                }
            }
            .searchable(text: $store.searchText, prompt: "Search receivers")
            .navigationTitle("Receivers")
        }
    }
}

#Preview {
    ReceiverListView()
}
