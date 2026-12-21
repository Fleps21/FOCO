# FOCO — Seu segundo cérebro

App de post-its para esvaziar a cabeça: você escreve ou fala tudo que está
pensando e o FOCO separa em **Tarefas**, **Ideias** e **Metas**.

## Arquivos

- `www/index.html` — o app inteiro em um arquivo só (funciona no navegador também)
- `android/` — casca Android nativa (WebView + voz nativa + backup em Downloads)
- `build-apk.sh` — compila e assina o APK sem Gradle
- `foco.apk` — APK pronto para instalar
- `foco.keystore` — chave de assinatura (senha guardada fora do repositório, em `.keypass`). **Guarde bem:**
  futuras atualizações do app precisam ser assinadas com a mesma chave,
  senão o Android exige desinstalar antes (e os post-its se perdem).

## v3.5 — colorido, igual à referência

- Felipe escolheu mais colorido: fundo lilás claro, topo roxo com
  formas laranja/rosa/verde, faixa do dia roxa, cards brancos e
  post-its em cores pastel (roxo, rosa, laranja, amarelo, verde, azul;
  as cores antigas em verde escuro viram a cor nova da mesma posição,
  sem perder a escolha de cada post-it), botão + laranja e abertura
  roxa com FOCO. branco e ponto amarelo.

## v3.4 — formato rotina

- Inspirado na referência que Felipe mandou (app de rotina): topo em
  bloco com marca e data, faixa "Hoje é <dia da semana>", post-its em
  lista de largura cheia com ícone grande pelo assunto (🍳 café, 🪥
  dentes, 🎒 escola...), horário em cima do título no assistente e
  menu inferior com ícone em bloco quadrado. Mantidos o preto e verde
  escuro e os cantos retos, sem copiar as cores infantis da referência.

## v3.3 — abertura animada de verdade

- A abertura virou nativa (MainActivity): FOCO. desliza da direita para
  o centro antes mesmo de o WebView carregar, e a tela sai para a
  esquerda. O ícone parado que o Android mostrava ao abrir foi removido
  (values-v31 + drawable transparente), então não há mais o FOCO. só
  surgindo parado no meio da tela.

## v3.2 — abertura animada + visual quadrado

- Ao abrir, **FOCO.** entra da direita para a esquerda, pausa e a tela
  sai para a esquerda (toque para pular; respeita "reduzir movimento").
- Layout quadrado: post-its, botões, campos, etiquetas, menu inferior e
  botão + com cantos retos, sem pílulas, círculos, sombras ou desfoque.

## v3.1 — horário alterável + menu do post-it

- Toque num horário sugerido pelo assistente (Tarefas, Metas ou Ideias)
  para alterar dia, hora e duração; o horário escolhido fica salvo no
  post-it, aparece nele com ◷ e vale para Agenda e lembretes. Dá para
  voltar à sugestão do assistente quando quiser.
- Cada post-it tem menu de três pontinhos (⋮) com Editar, Alterar
  horário, Fixar/Desfixar, Concluir/Reabrir e Excluir (com desfazer).

## v2.5 — atualização automática (mecanismo pronto)

O app verifica um `update.json` ao abrir (endereço configurável em
Ajustes) e, se houver `versionCode` maior, mostra faixa "Atualizar":
baixa o APK e abre o instalador. Falta hospedar `update.json` + APK
num endereço fixo (recomendado: GitHub Releases, grátis; o
`update.json` fica em raw.githubusercontent.com e o `apkUrl` aponta
para o asset da release). A cada versão nova: subir APK + atualizar
o `update.json` — o celular do Edy se atualiza sozinho, só confirmando
a instalação (exigência do Android fora da Play Store).

## v2.4 — Drive, Agenda e lembretes

Sem login novo: usa os apps do Google já logados no celular, via
compartilhamento (ShareProvider próprio, sem biblioteca externa).

- *Ideias*: botão "Exportar ideias para o Drive" gera documento
  `foco-ideias-AAAA-MM-DD.md` e abre a folha de compartilhar
- *Tarefas/Metas*: botão "Enviar para a Agenda do Google" gera `.ics`
  com tarefas datadas (horário do plano do assistente ou 9h no prazo)
  e próxima sessão de cada meta, todos com alarme de 15 min
- *Lembretes* (botão liga/desliga em Tarefas/Metas): notificações
  nativas 15 min antes de cada horário, reagendadas ao abrir/editar
  e após reiniciar o celular (AlarmManager + BootReceiver)

## v2.3 — capa enquadrada + assistente por aba

- Capa preta "FOCO." com fonte menor e margem segura (não corta mais
  no lançador Samsung)
- **Assistente** no topo de cada aba, entendendo o objetivo dela:
  - *Tarefas*: ordem sugerida (atrasadas e prazos primeiro, depois
    prioridade) com horários estimados a partir de agora e duração
    por tipo de atividade
  - *Metas*: próximo passo pequeno + rotina semanal sugerida conforme
    o tipo da meta (estudo, saúde, dinheiro, leitura, projeto...)
  - *Ideias*: sugestão leve para amadurecer uma ideia em 15 min
- Cada card do assistente pode ser ocultado/mostrado por aba

## v2.1 — minimalista + foto de fundo

- Visual limpo: fundo quase preto, bordas finas, sem emojis decorativos,
  post-its planos em cores pastel suaves, navegação discreta
- Cada post-it pode ter **foto de fundo** da galeria (comprimida
  automaticamente para caber no armazenamento), com controle de
  escurecimento (leve/média/forte) para o texto continuar legível
- Botões no editor: escolher/trocar foto, remover e **baixar a foto**
  de volta para a pasta Downloads
- Editor com prévia ao vivo do post-it enquanto você escreve
- Fotos entram no backup JSON automaticamente

## Melhorias da v2

- Busca e filtros (abertas / concluídas / fixadas) em cada aba
- Fixar post-it no topo 📌
- Prazo com etiquetas (Hoje / Amanhã / Atrasada) — detectado também no texto
  ("pagar a conta amanhã" já entra com prazo)
- Prioridade baixa/média/alta com bolinha colorida
- Barra de progresso do dia e conclusão direto da tela Foco
- Desfazer ao apagar ou concluir
- Backup: exportar/importar JSON (no APK salva na pasta Downloads)
- Voz nativa no APK (reconhecimento do Android em pt-BR, frases seguidas)
- Vibração ao salvar/concluir, botão Voltar fecha janelas e volta à aba Foco
- Migração automática dos dados da v1 (`foco_v1` → `foco_v2`)
- Acessibilidade: rótulos, foco visível, Esc fecha, Enter abre nota

## Como recompilar

Requer JDK 17 e o Android SDK em `sdk/` (platforms;android-34,
build-tools;34.0.0). Depois:

```bash
./build-apk.sh
```

## Instalar no celular

Transfira `foco.apk` para o aparelho e toque nele. O Android vai pedir
permissão para instalar apps de fontes desconhecidas — é normal para APK
fora da Play Store. Na primeira vez que usar o microfone, o app pede a
permissão de áudio.
