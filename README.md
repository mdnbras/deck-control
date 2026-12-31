# Deck Control

> Editor visual de macropads com teclas e encoders, feito com Kotlin Multiplatform (JVM Desktop) e Compose.

![Conceito visual do Deck Control](docs/images/deck-control-concept.webp)

*Imagem de apresentação conceitual; não é uma captura do aplicativo executando.*

## Visão geral

Deck Control é um HUD (painel sobreposto) com janela transparente **always-on-top**, permitindo visualizar atalhos de teclados customizados e montar layouts editáveis.

O layout de referência possui 12 teclas em grade 4 × 3 e 4 encoders. Cada encoder tem três comandos configuráveis: **pressionar**, **girar horário** e **girar anti-horário**. É possível acrescentar, mover ou remover teclas e encoders.

## Recursos do MVP (0.1)

- Layout pseudo-3D, atalhos visíveis e editor com arrastar/soltar.
- Adição e remoção de teclas e encoders; propriedades individuais.
- Presets de exemplo para CapCut e outros aplicativos via edição de JSON.
- Modos completo e compacto, ambos sempre no topo.
- Persistência local em `~/.deck-control/profile.json`.
- Simulação de clique e giro via interface (sem injeção de teclas).

## Como executar

Necessário JDK 17+ e Gradle 8.10+ instalados.

```bash
git clone https://github.com/mdnbras/deck-control.git
cd deck-control
gradle desktopRun
```

No Windows, para criar instalador:

```bash
gradle packageMsi
```

Esta versão **não inclui Gradle Wrapper**, aplicativo compilado ou testes de execução em hardware.

## Limitações reais

O configurador físico apresentado na imagem não expõe VID/PID, firmware ou protocolo HID. Portanto, este MVP **não lê os botões globalmente**, não configura o firmware, não intercepta atalhos do CapCut e não seleciona perfil automaticamente ao trocar o aplicativo em foco. Os atalhos de exemplo devem ser conferidos na versão instalada do editor.

A janela usa `alwaysOnTop`, mas ainda não oferece click-through do Windows. O modo compacto reduz os painéis, não redimensiona automaticamente a janela.

## Próximos passos

1. Identificar VID/PID USB e a saída de teclado/mouse do deck.
2. Capturar eventos por Windows Raw Input/JNA e associá-los aos componentes.
3. Detectar aplicação em foco e alternar perfis automaticamente.
4. Implementar click-through e controle global para alternar edição/visualização.
5. Implementar aceleração progressiva dos encoders e testes.
6. Empacotar versões Windows com CI e incluir wrapper Gradle.

## Notas

Layout e atalhos são dados locais em JSON; a aplicação não coleta telemetria.

![Configurador de referência](docs/images/reference-configurator.svg)
