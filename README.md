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
- Os lobbies principal, Nether e End são mundos distintos, separados do Survival. Cada um recebe um NPC cartógrafo protegido no centro; clique nele para abrir o menu RTP. /theworld gerarlobbies cria apenas os mundos ausentes; /theworld regenerarlobbies cria novas versões e preserva os mundos antigos. Faça backup antes de regenerar. /theworld exportlobbies exporta os três ZIPs individuais e também Lobby-Ultimate.zip, que reúne as três pastas de mundo no mesmo arquivo sem fundi-las.

## Obras contratadas

- /obra criar <jogador> entrega a Pá de Obra ao dono do terreno para marcar dois cantos com esquerdo/direito.
- /obra confirmar registra a área dentro do terreno próprio e ativa o contratado.
- Enquanto o contrato estiver ativo, o trabalhador só pode colocar/quebrar blocos dentro da área marcada; fora dela a proteção bloqueia as ações. Baús, barris, shulkers, entidades e combate ficam bloqueados para o contratado.
- /obra status mostra os contratos ativos; /obra encerrar <jogador> (dono) ou /obra sair (contratado) revoga o acesso. Os contratos ficam em work-orders.yml.
- A Pá de Obra e a Pá de Proteção têm identificadores diferentes e suas prévias de partículas aparecem ao segurar a ferramenta correspondente.

## Aluguel

- /aluguel abre o menu com itens, propriedades, anúncios próprios e aluguéis ativos.
- /aluguel item <preçoPorHora> anuncia um equipamento durável que estiver na mão. Para evitar duplicação, o aluguel aceita equipamentos/ferramentas/armaduras e não materiais consumíveis ou blocos.
- /aluguel terreno <preçoPorHora>, estando dentro do próprio terreno, anuncia a propriedade. O locatário recebe acesso ao terreno durante o prazo.
- No menu, o locatário escolhe 15/30 minutos, 1/6/12 horas ou 1/3/7 dias. O valor é pago antecipadamente ao proprietário. O item alugado retorna ao dono quando o prazo vence; o acesso ao terreno é removido automaticamente.
- /aluguel meus gerencia anúncios; a opção Meus Aluguéis mostra os prazos. /aluguel devolver <id> encerra uma locação antes do prazo, sem reembolso automático. Os dados ficam em rentals.yml.

## Tags e voo por rank

- /tags abre títulos por progressão: blocos quebrados, mobs/bosses derrotados, pesca, agricultura e nível geral. Ao atingir um requisito o jogador recebe aviso e pode equipar a tag no menu.
- VIP, SuperVIP, Dono e Admin usam tags de rank acima do nome; o rótulo também mostra ping e a vida aparece abaixo do nome. Cirilo01 recebe [DONO] [ADMIN].
- VIP e SuperVIP podem voar apenas no Survival, dentro do próprio terreno ou de um terreno compartilhado com eles. O voo é desligado ao sair da área ou entrar no Nether/End. O proprietário Cirilo01 (ou jogador com permissão de Dono/Admin) tem bypass de voo em qualquer mundo.
- /loja separa os itens por categorias e ordena equipamentos por família/nível. Ovos, ovos de invocação, Beacon e Elytra permanecem fora da loja.

## Pets por rank e loja

O comando `/pet` abre o companheiro desbloqueado ou a loja. Pet não é entregue gratuitamente a todo jogador: espécies básicas são compradas com moedas do servidor pelo menu `/pet loja`.

| Acesso | Companheiro | Habilidade extra |
|---|---|---|
| Compra com moedas | Mini Zombie | Regeneração periódica |
| Compra com moedas | Mini Skeleton | Força temporária |
| Compra com moedas | Mini Spider | Velocidade e salto |
| Compra com moedas | Mini Wolf | Instinto de caça: força |
| Compra com moedas | Mini Fox | Velocidade II |
| Compra com moedas | Mini Bee | Cura periódica |
| Compra com moedas | Mini Creeper | Pulso explosivo contra monstros comuns |
| Compra com moedas | Mini Blaze | Resistência ao fogo |
| Compra com moedas | Mini Iron Golem | Resistência a dano |
| Compra com moedas | Mini Enderman | Queda lenta |
| VIP | Mini Wither Boss | Pulso da Decadência e resistência |
| SuperVIP | Mini Warden | Pulso Sônico e resistência reforçada |
| Dono (Cirilo01) | Menu de formas | Todas as habilidades extras simultaneamente |

Todos os modelos são mini por padrão. O SuperVIP pode ajustar somente o tamanho do Mini Warden entre 0.35x e 1.5x. O dono pode escolher a forma visual no menu `/pet formas`, trocar para zombie ou outra forma listada e manter todas as habilidades; também pode ajustar a escala de 0.0625x até 16x, faixa nativa do atributo de escala do Minecraft.

Comandos: `/pet`, `/pet loja`, `/pet tipo <espécie>`, `/pet tamanho <valor>`, `/pet skin <nick>`, `/pet guardar`, `/pet equipar`, `/pet upgrade`.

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

Saldos ficam em economy.yml; anúncios em market.yml; terrenos em claims.yml; pets em pets.yml; progressão em progression.yml; e os baús virtuais na pasta enderchests/. Aluguéis ficam em rentals.yml e obras em work-orders.yml. Faça backup de todos esses dados antes de atualizar.

O anti-cheat incluído é básico e complementar. Recursos como eventos automáticos de Dragão, NPCs/caixas, pagamentos externos por webhook e uma GUI administrativa completa de terrenos não fazem parte desta compilação. A compilação bem-sucedida confirma que o código compila; testes dentro do servidor real ainda são necessários para validar comportamento, desempenho e compatibilidade com os plugins instalados.
