ContentView.swift
import SwiftUI

struct GlobalSDRView: View {
    var body: some View {
        NavigationStack {
            VStack(spacing: 20) {
                Image(systemName: "antenna.radiowaves.left.and.right")
                    .font(.system(size: 60))
                    .foregroundStyle(.blue)

                Text("GlobalSDR")
                    .font(.largeTitle)
                    .bold()

                Text("Explore and listen to online SDR receivers.")
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)

                Text("iPhone version in development")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .padding()
            .navigationTitle("GlobalSDR")
        }
    }
}

#Preview {
    GlobalSDRView()
}
