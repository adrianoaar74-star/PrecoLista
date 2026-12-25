# PreçoLista

Aplicativo Android simples no padrão **Google Material Design 3 (material.io)** para montar sua lista de compras escaneando etiquetas de preço do supermercado com a câmera — **100% offline**.

## Download do APK
**[⬇️ Baixar PrecoLista.apk (53 MB — versão 1.0.0 offline)](https://github.com/adrianoaar74-star/PrecoLista/raw/download/PrecoLista.apk)**

Você também pode acessar o arquivo diretamente pela branch [`download`](https://github.com/adrianoaar74-star/PrecoLista/tree/download) ou pela página de **[Releases](https://github.com/adrianoaar74-star/PrecoLista/releases/latest)**.

> Requisitos: Android 7.0 (API 24) ou superior. Ao instalar o APK diretamente no celular, permita a instalação de fontes desconhecidas quando solicitado pelo sistema.

## Funcionalidades
- **Scanner de etiquetas (CameraX + ML Kit OCR offline):**
  - Reconhece **preço principal** (inclui `R$`, preços quebrados em inteiro + centavos e erros comuns de OCR como `RS`).
  - Extrai **nome do produto**, **peso / volume / medida** (`500 g`, `1 kg`, `2 L`, `500 ml`, `12 un`, etc.).
  - Extrai ou **calcula automaticamente o preço por quilo / litro** (`R$/kg`, `R$/L`).
  - Captura **detalhes extras da etiqueta** (ex.: `De R$ ...`, `Oferta`, `Atacado`, `Val.`) e **código / EAN**.
  - Seleção rápida por chips quando a etiqueta apresenta mais de um preço (varejo / atacado / clube).
  - Suporte a **lanterna**, **foto da galeria**, **travar leitura** e **feedback por voz em português**.
- **Carrinho / Lista de compras (Material 3):**
  - Total da compra em tempo real, contagem de itens/unidades e subtotal dos itens marcados.
  - Selos compactos com nome, preço, peso, preço por kg/L, oferta/detalhes e código em cada item.
  - Controle de quantidade (`-` / `+`), checkbox, edição completa, adição manual e persistência local automática.
  - Suporte automático a tema claro e escuro.

## Testes
Execute os testes unitários do parser de etiquetas com:

```bash
gradle testDebugUnitTest
```
