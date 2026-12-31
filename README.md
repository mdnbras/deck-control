# Deck Control

> Monitor visual passivo de macropads · Kotlin Multiplatform (JVM Desktop) + Compose Desktop.

![Conceito visual do Deck Control](docs/images/deck-control-concept.webp)

*Imagem de apresentação original, conceitual (não uma captura da versão atual).*

## Como funciona

O configurador do fabricante continua sendo responsável por programar o deck. O Windows entrega o atalho ao CapCut ou ao aplicativo em foco **normalmente**. O Deck Control apenas observa o evento e destaca os componentes virtuais associados. Não envia teclas, não executa macros, não instala hooks para bloquear entrada e não altera firmware.

- Editor visual com teclas e encoders livremente posicionáveis, redimensionáveis e removíveis.
- Cada encoder tem três vínculos independentes: pressionar, girar horário, girar anti-horário. O HUD destaca a direção ou o clique e anima o indicador do encoder.
- HUD independente, sempre no topo, com escala, opacidade de fundo, posição e click-through no Windows. O editor fica acessível para desativar click-through ou ocultar o HUD.
- Windows Raw Input via JNA: teclado (incluindo combinações) e mouse (botões, roda vertical/horizontal), mesmo sem foco. Identificação pelo caminho do dispositivo quando fornecido pelo Windows.
- Persistência local retrocompatível em `~/.deck-control/profile.json`.

## Executar

JDK 17 e Gradle 8.12.1 recomendados (não há wrapper neste repositório).

```bash
git clone https://github.com/mdnbras/deck-control.git
cd deck-control
gradle desktopRun
```

No Windows, `gradle packageMsi` gera o instalador; `gradle desktopTest` compila e executa os testes de associação. O editor pode ser usado em outros sistemas, mas a captura global e o click-through são exclusivos do Windows.

## Configurar o macropad

1. Configure os atalhos reais com o software do fabricante, como já faz.
2. No editor, selecione uma tecla ou encoder; edite a descrição de cada ação.
3. Clique **Capturar**, aguarde aproximadamente 0,7 s e acione a tecla, o giro ou o clique físico que deseja associar. Há 15 s para captura. O atalho é registrado junto com a identificação do dispositivo, quando disponível.
4. Repita para os três eventos de cada encoder. A opção **Qualquer** remove o filtro de dispositivo; é possível digitar manualmente o atalho (ex.: `Shift+Right`, `Ctrl+B`, `WheelUp`, `F13`).
5. Ajuste a posição, a escala e a transparência do HUD, ative click-through e salve. Minimize o editor (não feche) e use o CapCut normalmente.

Os atalhos iniciais são exemplos; devem corresponder à configuração real. O botão **Pausar leitura** encerra o leitor global e permite trabalhar sem monitoramento.

## Arquitetura

- `Model.kt`: perfis, componentes, vínculos e configurações do HUD.
- `InputMatching.kt`: normalização, estados de modificadores por dispositivo e associação pura (testável).
- `WindowsRawInput.kt`: janela Win32 exclusiva de mensagens, registro Raw Input com `RIDEV_INPUTSINK | RIDEV_DEVNOTIFY`, leitura de `WM_INPUT`, identificação por `GetRawInputDeviceInfoW`, remoção do registro no encerramento; estilos do HUD via Win32.
- `Main.kt`: editor e janela HUD independente; captura explícita, destaque temporário e animações Compose.
- `ProfileStore.kt`: persistência JSON local.

A documentação Win32 de referência é [Using Raw Input](https://learn.microsoft.com/en-us/windows/win32/inputdev/using-raw-input) e [RegisterRawInputDevices](https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-registerrawinputdevices). Não é usado `RIDEV_NOLEGACY` nem há APIs de injeção de entrada.

## Limitações

- Eventos HID proprietários, controles multimedia enviados exclusivamente por Consumer Control, macros com múltiplas combinações e entrada sintética que não passa como Raw Input podem não ser detectados. Para tais casos, configure uma combinação de teclado reconhecível por ação no software do fabricante.
- Se duas ações emitirem a mesma combinação pelo mesmo dispositivo, ambas são destacadas e o editor indica ambiguidade, sem inventar a origem física. Vínculos específicos de dispositivo prevalecem sobre vínculos genéricos.
- Um dispositivo USB composto pode aparecer como interfaces separadas de mouse e teclado. A captura associa a interface que emitiu o evento; o caminho pode mudar ao reconectar em outra porta. Recapture quando necessário.
- Teclas de atalho do jogo/aplicativo, layouts de teclado diferentes e combinações entre dois teclados podem precisar de recaptura. O reconhecimento usa virtual-key codes do Windows (não texto digitado); modificadores de teclado são agrupados por dispositivo.
- A seleção automática por aplicativo não foi implementada. O campo executável antigo é preservado no JSON.
- A compatibilidade real com o seu macropad e com o click-through precisa ser confirmada em um Windows com o equipamento conectado. Os testes de CI não simulam hardware real.

## Privacidade

Os eventos são avaliados localmente e descartados quando não correspondem a vínculos cadastrados. Não há histórico de digitação, telemetria, envio de dados, armazenamento de eventos brutos ou execução de ações. Somente configurações explicitamente capturadas/editadas e salvas são persistidas. A entrada continua sendo entregue aos aplicativos mesmo durante a captura. Use um aplicativo de teste vazio se não quiser executar o atalho real ao capturar.

![Configurador de referência](docs/images/reference-configurator.svg)
