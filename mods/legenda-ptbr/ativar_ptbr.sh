#!/system/bin/sh
# Ativador de Portugues (PT-BR) para GTA V Android Port (com.playgta5.launcher)
# Compativel com: Shizuku (rish), adb shell, Linux/macOS (pasta MTP como argumento)
# 100% sem arquivos da Rockstar — usa os portuguese*.rpf ja instalados no aparelho.

set -e

if [ -n "$1" ]; then
    BASE="$1"
else
    BASE="/sdcard/Android/data/com.playgta5.launcher/files/game_data/data"
fi

# Permite passar a pasta raiz com.playgta5.launcher ou files/game_data tambem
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

if [ ! -f "$MANIFEST" ]; then
    echo "ERRO: manifest.json nao encontrado em: $MANIFEST"
    echo "Verifique se o jogo esta 100% baixado e se voce tem permissao (ADB ou Shizuku)."
    exit 1
fi

if [ ! -f "$LANG_DIR/portuguese.rpf" ] || [ ! -f "$LANG_DIR/portuguese_REL.rpf" ]; then
    echo "ERRO: portuguese.rpf ou portuguese_REL.rpf nao encontrado em: $LANG_DIR"
    exit 1
fi

PT_SIZE=$(wc -c < "$LANG_DIR/portuguese.rpf" | tr -d " \t\r\n")
PT_REL_SIZE=$(wc -c < "$LANG_DIR/portuguese_REL.rpf" | tr -d " \t\r\n")

echo "Tamanhos detectados:"
echo "  portuguese.rpf     = $PT_SIZE bytes"
echo "  portuguese_REL.rpf = $PT_REL_SIZE bytes"

# Backup automatico apenas na primeira vez (para poder restaurar ingles depois)
if [ ! -d "$BACKUP_DIR" ]; then
    mkdir -p "$BACKUP_DIR"
    cp "$LANG_DIR/american.rpf" "$BACKUP_DIR/american.rpf"
    cp "$LANG_DIR/american_REL.rpf" "$BACKUP_DIR/american_REL.rpf"
    cp "$MANIFEST" "$BACKUP_DIR/manifest.json"
    echo "Backup dos arquivos originais salvo em: $BACKUP_DIR"
fi

echo "Copiando arquivos de idioma PT-BR..."
cp "$LANG_DIR/portuguese.rpf" "$LANG_DIR/american.rpf"
cp "$LANG_DIR/portuguese_REL.rpf" "$LANG_DIR/american_REL.rpf"

echo "Atualizando manifest.json..."
sed -E \
  -e "s|(\[\"x64/data/lang/american\.rpf\",)[0-9]+(,[0-9]+\])|\1${PT_SIZE}\2|" \
  -e "s|(\[\"x64/data/lang/american_REL\.rpf\",)[0-9]+(,[0-9]+\])|\1${PT_REL_SIZE}\2|" \
  "$MANIFEST" > "$MANIFEST.tmp"

if [ ! -s "$MANIFEST.tmp" ]; then
    echo "ERRO: falha ao gerar manifest.json atualizado. Nenhuma alteracao aplicada no manifesto."
    rm -f "$MANIFEST.tmp"
    exit 1
fi

mv "$MANIFEST.tmp" "$MANIFEST"

# Verificacao final
NEW_AM=$(wc -c < "$LANG_DIR/american.rpf" | tr -d " \t\r\n")
NEW_AM_REL=$(wc -c < "$LANG_DIR/american_REL.rpf" | tr -d " \t\r\n")

if [ "$NEW_AM" = "$PT_SIZE" ] && [ "$NEW_AM_REL" = "$PT_REL_SIZE" ]; then
    echo ""
    echo "Ajustando tamanho (+40%) e altura das legendas acima do contador de FPS..."
    for FE in "$BASE/common/data/ui/frontend.xml" "$BASE/../common/data/ui/frontend.xml"; do
        if [ -f "$FE" ] && grep -q 'posY=".0051"' "$FE"; then
            [ ! -f "$FE.bak" ] && cp "$FE" "$FE.bak"
            ORIG_FE=$(wc -c < "$FE" | tr -d " \t\r\n")
            sed "s|posY=\".0051\"	sizeX=\"1.0\"     sizeY=\"0.167\"   |posY=\"-0.085\"	sizeX=\"1.40\"   sizeY=\"0.234\"   |" "$FE" > "$FE.tmp"
            NEW_FE=$(wc -c < "$FE.tmp" | tr -d " \t\r\n")
            if [ "$ORIG_FE" = "$NEW_FE" ]; then
                mv "$FE.tmp" "$FE"
                echo "  Legenda ajustada em: $FE ($NEW_FE bytes)"
            else
                rm -f "$FE.tmp"
            fi
        fi
    done
    echo ""
    echo "SUCESSO! PT-BR e ajuste de legendas aplicados com seguranca."
    echo "Feche o GTA V Launcher dos apps recentes e abra novamente."
else
    echo "AVISO: tamanho divergente apos copia ($NEW_AM / $NEW_AM_REL)."
    exit 1
fi
