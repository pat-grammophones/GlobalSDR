import Foundation

struct ReceiverService {
    func fetchReceivers() async throws -> [Receiver] {
        let url = URL(string: "https://map.openwebrx.de/api/receivers")!

        let (data, _) = try await URLSession.shared.data(from: url)

        let decoder = JSONDecoder()
        return try decoder.decode([Receiver].self, from: data)
    }
}
