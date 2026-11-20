cask "ptilo" do
  version "2.0.1"

  on_arm do
    sha256 "0000000000000000000000000000000000000000000000000000000000000000"

    url "https://github.com/HibernalGlow/Ptilo/releases/download/v#{version}/ptilo-v#{version}-arm64.dmg"
  end
  on_intel do
    sha256 "0000000000000000000000000000000000000000000000000000000000000000"

    url "https://github.com/HibernalGlow/Ptilo/releases/download/v#{version}/ptilo-v#{version}-x86_64.dmg"
  end

  name "Ptilo"
  desc "Material 3 Expressive Pixiv desktop and CLI client"
  homepage "https://github.com/HibernalGlow/Ptilo"

  livecheck do
    url "https://github.com/HibernalGlow/Ptilo/releases"
    strategy :github_latest
  end

  depends_on :macos

  app "Ptilo.app"
end
