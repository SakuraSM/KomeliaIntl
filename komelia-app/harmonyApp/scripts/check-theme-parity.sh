#!/usr/bin/env bash
set -euo pipefail

project_dir="$(cd "$(dirname "$0")/.." && pwd)"
base_colors="${project_dir}/entry/src/main/resources/base/element/color.json"
dark_colors="${project_dir}/entry/src/main/resources/dark/element/color.json"
source_root="${project_dir}/entry/src/main/ets"

assert_color() {
  local file="$1"
  local name="$2"
  local value="$3"
  if ! grep -Fq "\"name\": \"${name}\", \"value\": \"${value}\"" "${file}"; then
    echo "HarmonyOS theme token ${name} does not match Android value ${value}: ${file}" >&2
    exit 1
  fi
}

assert_color "${base_colors}" surface '#F4F7FB'
assert_color "${base_colors}" surface_container '#EAF0F7'
assert_color "${base_colors}" surface_high '#F8FBFE'
assert_color "${base_colors}" primary '#00638D'
assert_color "${base_colors}" primary_container '#D0E8FA'
assert_color "${base_colors}" on_surface '#13283E'
assert_color "${base_colors}" on_surface_variant '#465D74'
assert_color "${base_colors}" outline '#CCD8E5'

assert_color "${dark_colors}" surface '#09121E'
assert_color "${dark_colors}" surface_container '#172536'
assert_color "${dark_colors}" surface_high '#142538'
assert_color "${dark_colors}" primary '#70D9FF'
assert_color "${dark_colors}" primary_container '#203B53'
assert_color "${dark_colors}" on_surface '#EDF4FB'
assert_color "${dark_colors}" on_surface_variant '#B8C8DC'
assert_color "${dark_colors}" outline '#2B3B4E'

if grep -R -E -n "app\.color\.(surface|surface_container|surface_high)" \
  "${source_root}/pages" "${source_root}/components"; then
  echo 'Surface colors must use KomeliaColors so OLED remains distinct from Dark.' >&2
  exit 1
fi

echo "HarmonyOS theme parity check passed."
