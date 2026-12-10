#!/bin/sh
set -eu
mkdir -p "$1"
cd "$1"
revision=389b9f64be5aa4ae7a6bc6fe95ef20ce485ae5da
for file in vocab.txt model.safetensors; do
  curl --fail --silent --show-error --location --retry 3 "https://huggingface.co/minishlab/potion-base-2M/resolve/$revision/$file" -o "$file"
done
sha256sum -c <<'CHECKSUM'
f95ffde02ad06f63ae38eb9d400038cd5ccaf8411ec3cb650c6025113f96cbb8  model.safetensors
1394523a67ddd404a825428018c0582a6998bcfa044ecbcbf1f4d71adb94c61c  vocab.txt
CHECKSUM
