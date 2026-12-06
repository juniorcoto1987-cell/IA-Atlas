#!/usr/bin/env bash
set -Eeuo pipefail

OUT_DIR="test-output"
REMOTE_DIR="/sdcard/Android/data/com.iaatlas.app/files/Movies/IAAtlas"
mkdir -p "$OUT_DIR"

capture_logcat() {
  adb logcat -d -v time > "$OUT_DIR/logcat.txt" 2>&1 || true
}

on_exit() {
  local rc=$?
  if [[ "$rc" -ne 0 ]]; then
    echo "O teste Android falhou (código $rc). Coletando logcat..."
    capture_logcat
    if [[ -f "$OUT_DIR/logcat.txt" ]]; then
      grep -E -i "IAAtlasVideoTest|FATAL EXCEPTION|AndroidRuntime|MediaCodec|MediaMuxer|avc|aac|Exception|Error" "$OUT_DIR/logcat.txt" | tail -n 160 || true
    fi
  else
    capture_logcat
  fi
}
trap on_exit EXIT

fail() {
  echo "::error::$1"
  exit 1
}

echo "Aguardando ADB e Android..."
adb start-server
timeout 90 adb wait-for-device || fail "O ADB não detectou o emulador em 90 segundos."
BOOTED=""
for attempt in {1..45}; do
  BOOTED="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [[ "$BOOTED" == "1" ]]; then
    break
  fi
  sleep 2
done
[[ "$BOOTED" == "1" ]] || fail "O Android não concluiu a inicialização."

echo "Compilando e instalando o IA Atlas..."
gradle --no-daemon :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c || true
adb shell am force-stop com.iaatlas.app
adb shell am start -W -n com.iaatlas.app/.MainActivity --ez ia_atlas_ci_video_test true

echo "Aguardando o aplicativo renderizar o MP4 (limite: 6 minutos)..."
VIDEO=""
MARKER=""
for attempt in {1..180}; do
  MARKER="$(adb shell "cat '$REMOTE_DIR/ia_atlas_video_test_result.txt' 2>/dev/null" | tr -d '\r' || true)"
  case "$MARKER" in
    FAIL*)
      printf '%s\n' "$MARKER" > "$OUT_DIR/app-test-result.txt"
      fail "O próprio IA Atlas informou falha na exportação: $MARKER"
      ;;
  esac

  VIDEO="$(adb shell "find '$REMOTE_DIR' -maxdepth 1 -type f -name 'IA_Atlas_*.mp4' 2>/dev/null | sort | tail -n 1" | tr -d '\r' || true)"
  if [[ -n "$VIDEO" ]]; then
    SIZE="$(adb shell stat -c %s "$VIDEO" 2>/dev/null | tr -d '\r' || true)"
    if [[ "$SIZE" =~ ^[0-9]+$ ]] && (( SIZE > 2048 )); then
      break
    fi
  fi
  VIDEO=""
  sleep 2
done

if [[ -z "$VIDEO" ]]; then
  printf '%s\n' "$MARKER" > "$OUT_DIR/app-test-result.txt"
  fail "O app não criou um MP4 válido em seis minutos. Último resultado informado pelo app: ${MARKER:-nenhum}."
fi

echo "MP4 encontrado: $VIDEO"
adb pull "$VIDEO" "$OUT_DIR/IA-Atlas-teste-real.mp4"
[[ -s "$OUT_DIR/IA-Atlas-teste-real.mp4" ]] || fail "O MP4 foi encontrado no Android, mas não foi copiado corretamente."

ffprobe -v error \
  -show_entries stream=codec_type,codec_name,width,height \
  -show_entries format=duration,size \
  -of json "$OUT_DIR/IA-Atlas-teste-real.mp4" > "$OUT_DIR/ffprobe.json"

python3 - <<'PY'
import json
from pathlib import Path

data = json.loads(Path("test-output/ffprobe.json").read_text(encoding="utf-8"))
streams = data.get("streams", [])
video = next((s for s in streams if s.get("codec_type") == "video"), None)
audio = next((s for s in streams if s.get("codec_type") == "audio"), None)
duration = float(data.get("format", {}).get("duration", 0) or 0)

assert video is not None, "Faixa de vídeo ausente"
assert video.get("codec_name") == "h264", f"Codec de vídeo inesperado: {video.get('codec_name')}"
assert (video.get("width"), video.get("height")) == (480, 854), f"Resolução inesperada: {video.get('width')}x{video.get('height')}"
assert audio is not None, "Faixa de áudio ausente"
assert audio.get("codec_name") == "aac", f"Codec de áudio inesperado: {audio.get('codec_name')}"
assert duration >= 3.5, f"Duração muito curta: {duration:.2f}s"
print(f"MP4 VALIDADO: H.264 480x854 + AAC, duração {duration:.2f}s")
PY

printf 'SUCCESS\n%s\n' "$VIDEO" > "$OUT_DIR/app-test-result.txt"
echo "Teste real do IA Atlas concluído e MP4 validado."
