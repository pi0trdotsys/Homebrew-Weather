import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "dev.pi0trdotsys.homebrewweather",
  appName: "Homebrew Weather",
  webDir: "capacitor-www",
  // The page's own black, shown until it has drawn: otherwise the WebView flashes white after the splash screen.
  backgroundColor: "#000000",
  plugins: {
    // White icons on the black system bars, also when the phone uses its light theme.
    SystemBars: { style: "DARK" },
  },
};

export default config;
