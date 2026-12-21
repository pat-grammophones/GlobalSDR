import Foundation

struct Receiver: Identifiable, Codable {
    let id: String
    let name: String
    let location: String
    let url: URL
    let type: ReceiverType
    var frequency: Double?
    var isFavourite: Bool = false
}

enum ReceiverType: String, Codable, CaseIterable {
    case openWebRX = "OpenWebRX"
    case webSDR = "WebSDR"
    case kiwiSDR = "KiwiSDR"
}
