# GTA V Mobile BR — Launcher & Mods Open Source

Projeto brasileiro **open source** focado em localização **PT-BR**, melhorias de controles touch, mods nativos (como o **Polícia BR / Mini-LSPDFR Mobile**) e gerenciamento fácil de atualizações no Android — sem a dor de cabeça de re-baixar 12 GB a cada mod instalado.

**Créditos:** **Yran_Dev**  
*(Baseado no motor Android `Grand-V Mobile`)*

> [!IMPORTANT]
> **Aviso:** Este repositório **não contém o jogo completo da Rockstar Games** nem arquivos protegidos por direitos autorais (`.rpf` originais, modelos ou áudios). Trata-se de uma **edição voltada para testes, sandbox e instalação de mods** para a comunidade mobile.

---

## 📱 Requisitos e Dispositivo de Teste

- **Sistema:** Android 12+ (64-bit / `arm64-v8a`)
- **GPU:** Suporte a **Vulkan 1.3+**
- **RAM:** 8 GB+ recomendados (mínimo 6 GB)
- **Armazenamento:** ~15 GB livres para os dados base + espaço extra para mods
- **Aparelho usado nos testes:** **Samsung Galaxy (Adreno 830, Vulkan 1.3.284)**

---

## 🧩 Mods Incluídos na Pasta `mods/`

| Pasta | O que faz |
| :--- | :--- |
| [`mods/legenda-ptbr/`](mods/legenda-ptbr/) | Ativa menus e legendas em **Português (PT-BR)** e ajusta a posição/tamanho da legenda no `frontend.xml` para não sobrepor o contador de FPS. |
| [`mods/policia-br/`](mods/policia-br/) | Ferramentas e scripts nativos (`.ysc` + `RPF7 AES1/Zstd`) do **Mod Polícia BR**: 20 viaturas brasileiras, fardas EUP, ocorrências COPOM, voz de prisão, algemar, reforço PM/ROTA/Águia. |
| [`mods/setas-carro/`](mods/setas-carro/) | Documentação dos botões touch **`<` / `>`** para dirigir carros sem depender do analógico + botão **`PM`** no topo da tela. |

---

## 🚀 Arquitetura do Projeto (2 APKs)

1. **Launcher BR (APK Principal):**
   - Motor do jogo com controles touch otimizados (`<` `>` para direção, botão `PM`, layout limpo sem tampar o celular).
   - Sem trava rígida de `DOWNLOAD STORY` ao instalar mods.
   - Permite escolher onde salvar os dados e verificar atualizações incrementais.
2. **Mod Manager BR (Segundo APK — em desenvolvimento):**
   - Lê o catálogo [`manifest_mods.json`](manifest_mods.json) diretamente deste repositório.
   - Lista todos os mods disponíveis (Legenda PT-BR, Polícia BR, Viaturas, Fardas, Dublagem) para instalar/atualizar com **1 toque**, baixando apenas os arquivos necessários.

---

## 🤝 Contribuição (Open Source)

Contribuições são muito bem-vindas! Você pode abrir **Issues** com sugestões/bugs ou enviar **Pull Requests** com novos scripts `.ysc`, melhorias de HUD, traduções ou otimizações de memória para outros aparelhos Android.
