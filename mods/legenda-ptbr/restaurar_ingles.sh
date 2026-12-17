#!/system/bin/sh
# Restaura o idioma original (Ingles) a partir do backup criado pelo ativar_ptbr.sh
set -e

if [ -n "$1" ]; then
    BASE="$1"
else
    BASE="/sdcard/Android/data/com.playgta5.launcher/files/game_data/data"
fi

if [ -f "$BASE/files/game_data/data/manifest.json" ]; then
    BASE="$BASE/files/game_data/data"
elif [ -f "$BASE/game_data/data/manifest.json" ]; then
    BASE="$BASE/game_data/data"
elif [ -f "$BASE/data/manifest.json" ]; then
    BASE="$BASE/data"
fi

LANG_DIR="$BASE/x64/data/lang"
MANIFEST="$BASE/manifest.json"
BACKUP_DIR="$BASE/../../lang_backup_en"

if [ ! -f "$BACKUP_DIR/manifest.json" ]; then
    echo "ERRO: backup nao encontrado em $BACKUP_DIR"
    exit 1
fi

cp "$BACKUP_DIR/american.rpf" "$LANG_DIR/american.rpf"
cp "$BACKUP_DIR/american_REL.rpf" "$LANG_DIR/american_REL.rpf"
cp "$BACKUP_DIR/manifest.json" "$MANIFEST"
echo "SUCESSO! Arquivos originais em ingles restaurados."
