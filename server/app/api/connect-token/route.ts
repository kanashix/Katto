import 'server-only';
import { getAuthenticatedUser } from '../../../lib/auth';
import { createConnectTokenHandler } from '../../../lib/connect-token-handler';
import { getPluggyClient } from '../../../lib/pluggy';
import { createTokenLimiter } from '../../../lib/rate-limit';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

const handle = createConnectTokenHandler({
  authenticate: getAuthenticatedUser,
  client: getPluggyClient,
  limit: createTokenLimiter(),
});

export async function POST(request: Request) {
  return handle(request);
}
