# 🚗 Car Steering Arrow Buttons (`<` / `>`) Mod — GTA V Android Port (`v4.4.5`)

Este mod adiciona **botões direcionais `<` e `>`** no canto inferior esquerdo para dirigir carros no modo **CAR**, substituindo o analógico esquerdo apenas enquanto o jogador está dirigindo um carro.

## 📲 Download do APK Modificado
Baixe o APK pronto, alinhado e assinado (`v2/v3`) na aba de Releases deste fork:
👉 **[Download `GTA_V_v4.4.5_SetasCarro.apk` (Release `v4.4.5-car-arrows`)](https://github.com/Yran-Olv/GTA-V-android-PORT/releases/tag/v4.4.5-car-arrows)**

> *(O APK de 202 MB é publicado na GitHub Release em vez de commit Git devido ao limite de 100 MB por arquivo do Git.)*

---

## ✨ O que muda no jogo
- **Dois botões circulares grandes (`<` e `>`) no canto inferior esquerdo** apenas no modo Carro (`D == 1`, `C == true`):
  - `btn_steer_left` (`x = e0 + 54dp`, `y = bottom - 80dp`, raio `38dp`, ícone seta esquerda `0x16`)
  - `btn_steer_right` (`x = e0 + 142dp`, `y = bottom - 80dp`, raio `38dp`, ícone seta direita `0x19`)
- **Deslize contínuo do polegar (`modHandleSteerSlide`):** arrastar o polegar de `<` para `>` (e vice-versa) troca a direção instantaneamente sem precisar levantar o dedo.
- **Analógico esquerdo oculto e desativado somente em carros:** a pé (`D == 0`), bicicleta (`D == 2`), avião/helicóptero (`D == 3/4`), submarino (`D == 5`), natação (`D == 6`) e paraquedas (`D == 7`) mantêm o analógico esquerdo normal.
- **Compatível com ambos os modos de entrada:**
  - **Native Controller (padrão):** mapeia diretamente no eixo X do analógico esquerdo (`lx = -1.0f / +1.0f`, somando e limitando entre `-1.0f` e `+1.0f` se ambos forem pressionados) em `dev.muguet.GameActivity$1`, sem vazar eventos de teclado (`c0`) nem piscar ícones do HUD.
  - **Keyboard Mapping:** envia `KeyA` e `KeyD` automaticamente.
- **Compatível com o HUD Customizer:** usa `TouchControls.a()`, respeitando escala global, opacidade e personalização por botão no modo `CAR`.

---

## 🛠️ Resumo técnico das alterações (para desenvolvedores)
Modificações aplicadas apenas em `classes.dex` (`AndroidManifest.xml`, `resources.arsc`, `lib/*.so` e `assets/` preservados bit a bit do `GTA_V_v4.4.5-Release.apk`):

1. **`com/playgta5/launcher/controls/TouchControls.smali`**
   - `A()` (`:cond_19`, modo `CAR`): registra `btn_steer_left` (`KeyA`, ícone `0x16`) e `btn_steer_right` (`KeyD`, ícone `0x19`).
   - `onDraw(Canvas)`: oculta o desenho do analógico esquerdo quando `D == 1` (pulando direto para o loop de botões com os registradores invariantes preservados).
   - `onTouchEvent(MotionEvent)`:
     - Desativa a criação do toque de analógico esquerdo (`ma0.a = -2`) quando `D == 1` (`:cond_39` → `:cond_3a`).
     - Evita pulso de teclado em `c0` para `btn_steer_*` quando `w()` (Native Controller) está ativo.
     - Em `ACTION_MOVE`, chama `modHandleSteerSlide(ma0, x, y)` para trocar entre `btn_steer_left` e `btn_steer_right` ao deslizar o polegar.
2. **`dev/muguet/GameActivity$1.smali`**
   - No loop de botões ativos do modo Native Controller (`:cond_32`), intercepta `btn_steer_left` (`-1.0f`) e `btn_steer_right` (`+1.0f`), acumulando e aplicando clamp em `[-1.0f, 1.0f]` no eixo `lx` (`v26`).

---

## ⚠️ Aviso de instalação (nova assinatura)
Como este APK possui assinatura própria (diferente da chave privada do release oficial), o Android exige **desinstalar o APK anterior** antes de instalar.
- **Para não perder seus 15 GB de dados:** faça backup / mova `Android/data/com.playgta5.launcher/files/game_data` e `saves` antes de desinstalar (no Android 14/15, abra o novo APK uma vez para ele criar a nova pasta `files/` com o UID correto e depois mova `game_data` e `saves` para dentro dela).
