#!/usr/bin/env bash
# Update the Ptilo Homebrew cask's version and sha256 values for a release tag.
# Usage: ./update-cask.sh <tag> [--asset-dir DIR] [cask-file]
set -euo pipefail

usage() {
  echo "Usage: $0 <tag> [--asset-dir DIR] [cask-file]" >&2
}

tag="${1:-}"
if [ -z "$tag" ]; then
  usage
  exit 1
fi
shift

asset_dir=""
cask_file="homebrew/Casks/ptilo.rb"

while [ $# -gt 0 ]; do
  case "$1" in
    --asset-dir)
      asset_dir="${2:-}"
      if [ -z "$asset_dir" ]; then
        echo "--asset-dir requires a directory" >&2
        exit 1
      fi
      shift 2
      ;;
    *.rb)
      cask_file="$1"
      shift
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage
      exit 1
      ;;
  esac
done

version="${tag#v}"
if [ -z "$version" ] || [ "$version" = "$tag" ]; then
  echo "Tag must look like v2.0.1 (got: $tag)" >&2
  exit 1
fi
if [ ! -f "$cask_file" ]; then
  echo "Cask file not found: $cask_file" >&2
  exit 1
fi

shas=()
for arch in arm64 x86_64; do
  asset="ptilo-v${version}-${arch}.dmg"
  if [ -n "$asset_dir" ]; then
    file="${asset_dir%/}/${asset}"
    if [ ! -f "$file" ]; then
      echo "Missing asset: $file" >&2
      exit 1
    fi
    sha="$(shasum -a 256 "$file" | awk '{print $1}')"
  else
    url="https://github.com/HibernalGlow/Ptilo/releases/download/v${version}/${asset}"
    tmp="$(mktemp -t ptilo-dmg.XXXXXX)"
    trap 'rm -f "$tmp"' EXIT
    curl -fL --retry 3 "$url" -o "$tmp"
    sha="$(shasum -a 256 "$tmp" | awk '{print $1}')"
    rm -f "$tmp"
    trap - EXIT
  fi
  shas+=("$sha")
done

ruby -e '
  version = ARGV[0]
  shas = ARGV[1, 2]
  path = ARGV[3]
  text = File.read(path)
  text.sub!(/^  version "[^"]*"$/, "  version \"#{version}\"") or abort "version line not found"
  i = 0
  text.gsub!(/^([ \t]*)sha256 "[0-9a-f]{64}"$/) do
    indent = Regexp.last_match(1)
    replacement = "#{indent}sha256 \"#{shas[i]}\""
    i += 1
    replacement
  end
  abort "expected 2 sha256 lines, found #{i}" unless i == 2
  File.write(path, text)
' "$version" "${shas[0]}" "${shas[1]}" "$cask_file"

echo "Updated $cask_file to version $version"
