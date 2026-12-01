# The World SMP — Core

Plugin principal do servidor **The World SMP**, compilado para Paper 26.3 e Java 25. O nome técnico do plugin e a pasta plugins/CirilandCore/ permanecem iguais para preservar os dados das instalações anteriores.

## Compilação e instalação

1. Faça backup de plugins/CirilandCore/, dos mundos e do servidor.
2. Baixe o artefato **CirilandCore** na aba Actions deste repositório.
3. Extraia o ZIP e envie o JAR para plugins/.
4. Reinicie o servidor. Não apague economy.yml, market.yml, claims.yml, pets.yml ou a pasta enderchests/.
5. Confirme os nomes dos mundos em config.yml.

## Comandos principais

- /spawn, /netherlobby, /endlobby e /rtp.
- /loja para a loja do servidor.
- /sell ou /vender para abrir a central de vendas de itens.
- /money, /pay <jogador> <valor> e /baltop.
- /mercado ou /ah para abrir o The World Market.
- /ah sell <preço> para anunciar o item da mão. Também aceita /mercado vender <preço>. Exemplo: /ah sell 2.5k.
- /ah meus para gerenciar anúncios próprios. Clique em um anúncio seu para cancelar e recuperar o item.
- /kit para abrir o painel de kits.
- /enderchest ou /ec para abrir o armazenamento virtual conforme o rank.
- /pet para chamar e configurar o companheiro.
- /jobs ou /trabalho para trabalhos e progressão.
- /tags para escolher tags desbloqueadas.
- /terreno criar|deletar|info|convidar <jogador>|aceitar|sair.
- /theworld setspawn <principal|nether|end>, /theworld reload, /theworld gerarlobbies, /theworld regenerarlobbies e /theworld exportlobbies.

## The World Market (Auction House)

O /ah e o /mercado abrem o mesmo sistema e compartilham a mesma economia. O menu inicial separa **Comprar itens** de **Seus anúncios**. A compra é organizada em Armaduras, Utensílios, Itens de PvP, Blocos, Miscelânea, Comida, Recursos e Decoração, com paginação.

Para anunciar, segure o item e use /ah sell <preço>. O anúncio é persistido em market.yml, mostra o vendedor e o preço, e aparece na área de anúncios próprios do vendedor. O vendedor pode cancelar o anúncio e recuperar o item. Cada anúncio dura 24 horas; se não for comprado, o item volta automaticamente ao vendedor ou fica guardado para retirada quando ele entrar. Use /ah coletar para retirar devoluções pendentes. Compras transferem saldo entre comprador e vendedor; não dependem de o vendedor estar online. Os anúncios são filtrados pela categoria do item (por exemplo, maçãs em Comida). O sistema mantém anúncios antigos que já estavam salvos em market.yml.

Limites iniciais de anúncios ativos: 5 para jogadores, 20 para VIP, 30 para SuperVIP e 100 para Admin/Dono. Itens de ferramenta de proteção do terreno não podem ser anunciados. A loja oficial não vende ovos nem ovos de invocação, Elytra, Beacon ou itens raros de progressão como netherita, Totem, Maça e Tridente; esses itens ficam para obtenção no jogo ou negociação entre jogadores.

## Ender Chest virtual por rank

O armazenamento usa páginas de 27 espaços, com navegação dentro do menu e salvamento automático. Os dados ficam separados em plugins/CirilandCore/enderchests/<UUID>/<página>.yml.

| Rank | Páginas | Espaços de armazenamento |
|---|---:|---:|
| VIP | 10 | 270 |
| SuperVIP | 50 | 1.350 |
| Admin | 100.000 | 2.700.000 |
| Dono | 100.000 | 2.700.000 |

O limite de 100.000 páginas é uma capacidade técnica muito alta, não infinito literal. As permissões de rank existentes (ciriland.rank.vip, ciriland.rank.supervip, ciriland.rank.dono e ciriland.admin) liberam automaticamente a capacidade correspondente. Também existem os nós opcionais theworld.enderchest.vip, theworld.enderchest.supervip e theworld.enderchest.infinite.

## Terrenos e lobbies

- Kit Proteção entrega uma pá dourada marcada por identificador interno; renomear na bigorna não remove sua função.
- Clique esquerdo no bloco para o primeiro canto e direito para o segundo. A prévia da área é atualizada por partículas enquanto a seleção está ativa. Depois use /terreno criar.
- /kit abre o painel visual. Os itens recebidos têm o nome do kit no próprio item. O dono Cirilo01 (comparação sem diferenciar maiúsculas/minúsculas) tem acesso ao Kit Dono sem depender de uma permissão LuckPerms e sem cooldown. O cooldown padrão dos demais kits é configurável em kits.cooldown-seconds.
- Os lobbies principal, Nether e End são mundos distintos. /theworld regenerarlobbies cria novas versões e preserva os mundos antigos. Faça backup antes de regenerar.

## Pets e progressão

O sistema de pets oferece comandos de comportamento, equipamento, upgrades, combate controlado, mineração, madeira, construção simples, energia/fadiga e reação à agressão repetida do próprio dono. Os pets não selecionam jogadores ou chefes como alvos; o sistema limita o dano recebido e bloqueia dano de pet contra jogadores, com exceção da defesa não letal contra o próprio dono quando o pet está irritado.

A IA é baseada em regras e verificações do mundo, não uma inteligência geral que conhece automaticamente todas as mecânicas. O ataque aéreo de clava é uma simulação de salto e mergulho; não reproduz perfeitamente a pilotagem de elytra de um jogador.

O painel /jobs evolui Mineração, Combate, Lenhador, Pesca e Agricultura. O nível geral desbloqueia tags. As tags usam equipes de scoreboard para aparecer sobre o nome.

### Visual 3D opcional (BetterModel)

Para modelos humanoides e animações, instale BetterModel 3.8.0 compatível com Paper 26.3:
https://hangar.papermc.io/toxicity188/BetterModel/versions/3.8.0

A integração procura o modelo theworld_companion em plugins/BetterModel/models/ e aceita skins de contas Minecraft. Um modelo personalizado precisa ser criado/importado e ter animações com nomes como idle, walk, happy, angry, sleep, attack, slam, jump e work. Os clientes também precisam aceitar o pacote de recursos do BetterModel. Sem BetterModel e um modelo preparado, o pet continua com aparência vanilla. O plugin também força a entidade do companheiro a permanecer visível e remove efeitos de invisibilidade reaplicados.

## LuckPerms

LuckPerms é recomendado para atribuir ranks e permissões:
https://github.com/LuckPerms/LuckPerms

Exemplos:
- /lp group vip permission set ciriland.rank.vip true
- /lp group supervip permission set ciriland.rank.supervip true
- /lp group dono permission set ciriland.rank.dono true

## Dados e segurança

Saldos ficam em economy.yml; anúncios em market.yml; terrenos em claims.yml; pets em pets.yml; progressão em progression.yml; e os baús virtuais na pasta enderchests/. Faça backup de todos esses dados antes de atualizar.

O anti-cheat incluído é básico e complementar. Recursos como eventos automáticos de Dragão, NPCs/caixas, pagamentos externos por webhook e uma GUI administrativa completa de terrenos não fazem parte desta compilação. A compilação bem-sucedida confirma que o código compila; testes dentro do servidor real ainda são necessários para validar comportamento, desempenho e compatibilidade com os plugins instalados.
