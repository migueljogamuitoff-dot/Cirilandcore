# The World SMP — Core

Plugin principal do servidor **The World SMP** para Paper 26.3 / Java 25. O nome técnico do plugin e a pasta de dados continuam `CirilandCore` para preservar a compatibilidade dos arquivos já instalados.

## Compilação
O GitHub Actions compila o projeto e publica o artefato **CirilandCore** (JAR dentro do ZIP do artefato).

## Instalação
1. Faça backup completo do servidor e principalmente do mundo Survival.
2. Baixe o artefato CirilandCore na aba Actions do GitHub.
3. Extraia o ZIP do artefato e coloque o JAR em `plugins/`.
4. Inicie o servidor uma vez para gerar `plugins/CirilandCore/config.yml`.
5. Ajuste os nomes em `worlds:` para os nomes reais dos mundos.
6. Reinicie o servidor.
7. No lobby principal, fique no ponto elevado voltado para a praça e execute `/ciriland setspawn principal`. Para os outros lobbies use `/ciriland setspawn nether` e `/ciriland setspawn end`.

## Comandos
- `/spawn`, `/netherlobby`, `/endlobby`
- `/rtp` — menu de teleporte para Survival, Nether e End.
- `/loja`, `/sell` ou `/vender`
- `/money`, `/pay <jogador> <valor>`, `/baltop`
- `/mercado`, `/mercado vender <preço>`, `/mercado meus`
- `/kit` — abre o painel visual de kits; também aceita `/kit <nome>`.
- `/terreno criar|deletar|info|convidar <jogador>|aceitar|sair`
- `/ciriland setspawn <principal|nether|end>`, `/ciriland reload`, `/ciriland gerarlobbies`, `/ciriland regenerarlobbies`, `/ciriland exportlobbies`

## Regras de mundos
Os valores iniciais em `config.yml` configuram:
- Lobby principal, lobby Nether e lobby End: PvP desligado, mobs desligados e construção bloqueada.
- Survival: PvP desligado, mobs ligados e construção liberada (proteções por terreno).
- Nether e End: PvP ligado, mobs ligados e construção liberada.

Os nomes de mundos são exemplos. Confirme os nomes reais no painel/servidor antes de usar.

## Terrenos e kits\n- O kit Proteção entrega uma pá dourada marcada internamente. Ela tem nome azul-claro **PÁ DE PROTEÇÃO**; renomeá-la na bigorna não remove a identificação especial.\n- Clique esquerdo em um bloco para marcar o primeiro canto e clique direito para marcar o segundo. Depois use `/terreno criar`.\n- `/kit` abre o painel visual. O cooldown é configurável em `kits.cooldown-seconds`.\n- `/ciriland regenerarlobbies` cria novos mundos de lobby com sufixo de versão e preserva os mundos antigos; os comandos passam a apontar para os novos. Faça backup antes de executar.\n\n## Permissões (LuckPerms)\nLuckPerms é opcional, mas recomendado para gerenciar VIP e permissões. O The World SMP usa os nós Bukkit padrão, que LuckPerms controla sem precisar de integração adicional. Repositório oficial: https://github.com/LuckPerms/LuckPerms\nExemplos: `/lp group vip permission set ciriland.rank.vip true` e `/lp group supervip permission set ciriland.rank.supervip true`.\n\n## Segurança
O plugin inclui verificações básicas contra velocidade anormal, alcance de ataque e stacks inválidos, além de alertas para operadores. Também reforça operações da loja/mercado. Isso é uma camada complementar: mantenha Paper e plugins atualizados, faça backups e use um anti-cheat dedicado e atualizado para proteção mais abrangente. Nenhum anti-cheat ou anti-dupe pode garantir bloqueio de todo exploit.

## Dados
Saldos, anúncios, terrenos e cooldowns são salvos em arquivos YAML dentro de `plugins/CirilandCore/`. Faça backup desses arquivos antes de atualizar.

## Observações importantes
- Os mapas dos três lobbies são mundos separados e não são incluídos neste JAR.
- Kits VIP/SuperVIP ainda dependem de atribuição de permissões por um administrador; não existe confirmação automática de pagamento por webhook neste plugin.
- Recursos avançados como evento automático do Dragão, NPCs/caixas e GUI completa de permissões de terrenos ainda precisam de implementação e testes próprios.
- Teste primeiro em cópia/servidor de homologação. O build bem-sucedido comprova compilação, não valida todos os comportamentos dentro de um servidor ativo.
