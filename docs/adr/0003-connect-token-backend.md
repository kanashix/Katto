# ADR 0003 — Node.js com TypeScript para emissão de Connect Tokens

- Estado: adotado no backend Next.js preparado em `server/`; autenticação e implantação ainda pendentes.
- Data da pesquisa: 13/11/2026.
- Escopo: escolher a tecnologia do endpoint server-side de conexão Pluggy. O Android continua em Kotlin/Compose e o modo local não depende desse servidor.

## Contexto e decisão

Antes desta integração, o Katto não tinha backend, infraestrutura ou linguagem de servidor estabelecidos. O endpoint inicial faz autenticação, autorização de propriedade e chamadas HTTP ao provedor; não exige processamento numérico pesado. A escolha recomendada é **Node.js com TypeScript**, usando `pluggy-sdk` e um cliente reutilizado por processo.

O principal motivo é reduzir código de integração mantido pelo Katto: há SDK oficial tipado e exemplo oficial de endpoint de token nessa stack. A escolha é de adequação ao projeto, não uma medição de que Node.js seja mais rápido ou mais seguro que as alternativas. O código do exemplo oficial não deve ser publicado sem acrescentar autenticação e autorização próprias. [SDK oficial Node](https://github.com/pluggyai/pluggy-node), [quickstart de token](https://github.com/pluggyai/quickstart/tree/master/examples/vercel-node-connect-token).

## Comparação das alternativas

| Alternativa | Encaixe neste endpoint | Decisão para o Katto |
| --- | --- | --- |
| Node.js + TypeScript | SDK oficial, contratos tipados e exemplo de token. Permite um serviço pequeno com validação explícita na fronteira HTTP. | Recomendado para começar o backend. |
| Python | REST implementa o mesmo fluxo; faz sentido se a operação já tiver serviços Python. O cliente Python citado pela documentação é comunitário. | Boa segunda opção se a equipe ou infraestrutura for Python. |
| PHP | Pode chamar a API REST com a mesma fronteira de segurança. Não foi listado SDK oficial PHP na página consultada. | Preferir se já houver backend PHP mantido. Não é necessário introduzi-lo só para esse endpoint. |
| C# / .NET | SDK oficial `Pluggy.SDK`; adequado se o servidor já usar ASP.NET. | Alternativa igualmente viável em uma operação .NET existente. |
| Java | SDK oficial `ai.pluggy:pluggy-java`; pode servir bem em backend JVM existente. | Não traz vantagem suficiente apenas por o aplicativo ser Android. |
| cURL | Cliente de linha de comando para requisições HTTP; não implementa servidor, sessão de usuário ou autorização de endpoint. | Usar no diagnóstico e em exemplos; não é uma linguagem de backend. |

A lista de SDKs oficiais consultada contempla Node.js, .NET e Java; todos acessam os mesmos endpoints HTTP. A documentação menciona cliente Python comunitário e geração de clientes a partir de OpenAPI. Isso não impede Python ou PHP de realizar a integração via REST. [SDKs server-side](https://docs.pluggy.ai/en/reference/server-sdks).

As avaliações de custo de manutenção e preferência da tabela são inferências para um projeto novo. Se houver equipe, hospedagem ou serviço já operacional em uma das outras linguagens, essa familiaridade pode justificar outra escolha. Não foi realizado benchmark entre linguagens.

## Contrato do endpoint

A implementação inicial usa `POST /api/connect-token` e exige uma sessão autenticada do Katto. O adaptador de autenticação retorna `null` até a integração de login, conforme escolha explícita do usuário. Um `clientUserId` opcional no corpo só é aceito se coincidir com a identidade verificada; o valor enviado à Pluggy vem sempre da sessão. Segredos, `itemId`, URLs de webhook e callbacks arbitrários não são aceitos. Reconexão ainda não foi implementada.

O servidor deriva uma referência estável e opaca do usuário autenticado. Em uma atualização, resolve o `itemId` da conexão persistida e verifica que pertence ao mesmo usuário **antes** de pedir o token. `clientUserId` auxilia associação, mas não substitui a autorização do Katto. Nova conexão e atualização precisam de testes de isolamento entre dois usuários.

Na Pluggy, `/auth` emite API Key com validade de duas horas; `/connect_token` retorna `accessToken`, limitado a 30 minutos e ao escopo de conexão. Dados detalhados continuam a ser consultados pelo backend. O identificador do usuário deve estar em `options.clientUserId`; enviá-lo na raiz é ignorado pelo provedor. Emita um novo Connect Token a cada nova conexão ou atualização. [Contrato de autenticação](https://docs.pluggy.ai/en/reference/authentication).

O retorno do Katto usa `Cache-Control: no-store` e não é armazenado em cache público, banco Android ou backup. Tokens e corpos financeiros não entram em logs. `CLIENT_ID`, `CLIENT_SECRET` e API Key são exclusivos do backend e ficam fora do Git. HTTPS e configuração de destinos confiáveis são requisitos de implantação.

## Cache, concorrência e limites

O SDK consultado mantém a API Key em sua instância e consulta a expiração antes de reutilizá-la. Criar um cliente por requisição descarta esse benefício; manter uma instância por processo é a linha de base. [Código de autenticação do SDK](https://github.com/pluggyai/pluggy-node/blob/master/src/baseApi.ts).

Antes da produção, testar concorrência na renovação: uma instância reutilizada não deve ser presumida como bloqueio de chamadas simultâneas. Adotar single-flight por processo ou cache protegido com expiração e coordenação entre instâncias se o volume exigir. Não persistir segredos sem proteção só para obter cache.

A referência atual informa `POST /auth` limitado a 360 requisições por minuto por IP, compartilhadas entre processos com o mesmo IP de saída. Reutilizar a API Key evita autenticar a cada token. Para `429`, respeitar os cabeçalhos de espera e aplicar retentativa limitada; o Katto também precisa de limite próprio por usuário e IP para emissão de sessões. A página consultada não publica um número específico para `/connect_token`; não inventar esse limite. [Rate limits](https://docs.pluggy.ai/en/reference/rate-limits).

## Núcleo ilustrativo em TypeScript

O exemplo abaixo demonstra a chamada correta do SDK, não um servidor pronto. `requireSession`, `ownedItemId` e `consumeQuota` representam dependências obrigatórias da implementação futura; não são bibliotecas fornecidas nesta entrega. Validação do corpo, erros HTTP sanitizados, limites, persistência de sessão e testes ainda devem ser implementados.

```ts
import { PluggyClient } from 'pluggy-sdk';

function requiredEnv(name: 'CLIENT_ID' | 'CLIENT_SECRET'): string {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`Configuração ausente: ${name}`);
  return value;
}

// Instanciar no servidor e falhar na inicialização se as variáveis faltarem.
const pluggy = new PluggyClient({
  clientId: requiredEnv('CLIENT_ID'),
  clientSecret: requiredEnv('CLIENT_SECRET'),
});

async function createConnectSession(request: ValidatedRequest) {
  const user = await requireSession(request);
  await consumeQuota(user.id, request.sourceIp);
  const itemId = request.connectionId
    ? await ownedItemId(user.id, request.connectionId)
    : undefined;

  // A assinatura foi conferida no código do SDK: itemId, options.
  const { accessToken } = await pluggy.createConnectToken(itemId, {
    clientUserId: user.pluggyReference,
    avoidDuplicates: true,
  });

  return { accessToken }; // Resposta HTTP com Cache-Control: no-store.
}
```

Não adotar a menor versão de Node mencionada em um README histórico sem conferir o pacote fixado: `engines` no `package.json` consultado é mais restritivo. Na implementação, escolher uma versão LTS que satisfaça o pacote efetivamente instalado, fixar dependências e revisar mudanças do provedor. O trecho não foi executado contra a Pluggy e nenhuma credencial foi solicitada. [Assinatura de `createConnectToken`](https://github.com/pluggyai/pluggy-node/blob/master/src/client.ts), [requisitos do pacote](https://github.com/pluggyai/pluggy-node/blob/master/package.json).

## Validação necessária antes de ativar

- Sem sessão do Katto: recusar antes de chamar a Pluggy; usuário A não recebe token para conexão de B.
- Corpo inválido ou tentativa de sobrescrever opções de identidade/destino: recusar.
- Reutilização/renovação da API Key, requisições concorrentes e `429`: testes com respostas controladas.
- Timeout e indisponibilidade do fornecedor: resposta recuperável, sem vazar segredo ou duplicar trabalho sem limite.
- Token expirado, nova conexão, reconexão, cancelamento e consentimento: teste de sandbox e do fluxo Android.
- Segredos e tokens ausentes de APK, bundle do preview, banco, backup e logs.

O preview visual não cria Connect Tokens e não faz chamadas bancárias. Escolher a stack não equivale a implantar ou contratar o serviço.

## Implementação preparada

A [rota Next.js](../../server/app/api/connect-token/route.ts) usa um singleton lazy protegido por `server-only`. O usuário deve preencher o ambiente do servidor manualmente; nenhum segredo real foi lido ou alterado durante a implementação. A rota permanece fechada até a configuração de login. Para sessões com cookies, a integração deve incluir proteção CSRF/SameSite ou validação de origem; aceitar JSON não substitui essa proteção.

Foram adicionados 18 testes de fronteiras e verificadas tipagem, build e resposta HTTP 401 sem cache. O limitador atual é por processo; produção com múltiplas instâncias exige armazenamento compartilhado. A [documentação do serviço](../../server/README.md) registra execução, contrato e limites.
