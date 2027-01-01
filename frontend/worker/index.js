// Replaces nginx on Cloudflare. The browser only talks to this site, so the refresh cookie
// (SameSite=Strict, Path=/api/auth) keeps working and no CORS is needed.
export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname.startsWith('/api/')) {
      const target = new URL(url.pathname + url.search, env.API_ORIGIN);
      const upstream = new Request(target, request);
      // Never pass on an address the visitor invented; only Cloudflare's own value.
      upstream.headers.delete('X-Forwarded-For');
      const ip = request.headers.get('CF-Connecting-IP');
      if (ip) upstream.headers.set('X-Forwarded-For', ip);
      upstream.headers.set('X-Forwarded-Proto', 'https');
      try {
        // The body is passed through as a stream, so AI teacher answers appear word by word.
        return await fetch(upstream, { redirect: 'manual' });
      } catch {
        return Response.json({ status: 502, title: 'API unreachable' }, { status: 502 });
      }
    }

    // Only files that do not exist get here. Pages get the app; a missing script or image gets a
    // real 404, so an old open tab fails clearly after an update instead of loading HTML as code.
    // Decided by the path, not the Accept header: link previews do not ask for text/html.
    const isFile = /\.[a-z0-9]+$/i.test(url.pathname);
    if ((request.method === 'GET' || request.method === 'HEAD') && !isFile) {
      return env.ASSETS.fetch(new Request(new URL('/', url), request));
    }
    return new Response('Not found', { status: 404 });
  },
};
