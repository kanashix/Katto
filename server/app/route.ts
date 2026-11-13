export function GET() {
  return Response.json(
    { service: 'Katto Pluggy API', endpoint: 'POST /api/connect-token' },
    { headers: { 'Cache-Control': 'no-store' } },
  );
}
