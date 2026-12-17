#!/system/bin/sh
# Ajusta tamanho (+40%) e altura (+9% acima do contador de FPS) das legendas no GTA V Android Port
# Preserva exatamente 26.194 bytes no frontend.xml (mesmo tamanho do manifest.json) e a linha do minimapa.

set -e

if [ -n "$1" ]; then
    BASE="$1"
else
    BASE="/sdcard/Android/data/com.playgta5.launcher/files/game_data"
fi

if [ -d "$BASE/files/game_data" ]; then
    BASE="$BASE/files/game_data"
elif [ -d "$BASE/game_data" ]; then
    BASE="$BASE/game_data"
fi

OLD_SEG='posY=".0051"	sizeX="1.0"     sizeY="0.167"   '
NEW_SEG='posY="-0.085"	sizeX="1.40"   sizeY="0.234"   '

PATCHED=0
for REL in "data/common/data/ui/frontend.xml" "common/data/ui/frontend.xml"; do
    TARGET="$BASE/$REL"
    if [ -f "$TARGET" ]; then
        if [ ! -f "$TARGET.bak" ]; then
            cp "$TARGET" "$TARGET.bak"
        fi
        if grep -q 'posY="-0.085"' "$TARGET"; then
            echo "Ja ajustado: $TARGET"
            PATCHED=$((PATCHED + 1))
            continue
        fi
        ORIG_SIZE=$(wc -c < "$TARGET" | tr -d " \t\r\n")
        sed "s|posY=\".0051\"	sizeX=\"1.0\"     sizeY=\"0.167\"   |posY=\"-0.085\"	sizeX=\"1.40\"   sizeY=\"0.234\"   |" "$TARGET" > "$TARGET.tmp"
        NEW_SIZE=$(wc -c < "$TARGET.tmp" | tr -d " \t\r\n")
        if [ "$ORIG_SIZE" = "$NEW_SIZE" ] && grep -q 'posY="-0.085"' "$TARGET.tmp"; then
            mv "$TARGET.tmp" "$TARGET"
            echo "OK ($NEW_SIZE bytes): $TARGET"
            PATCHED=$((PATCHED + 1))
        else
            rm -f "$TARGET.tmp"
            echo "AVISO: nao foi possivel aplicar em $TARGET (tamanho $ORIG_SIZE -> $NEW_SIZE)"
        fi
    fi
done

if [ "$PATCHED" -gt 0 ]; then
    echo "SUCESSO! Legendas ajustadas (+40% tamanho e acima do contador de FPS)."
else
    echo "ERRO: nenhum frontend.xml encontrado em $BASE"
    exit 1
fi
