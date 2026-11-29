export function widgetScope(raw: string, server: string | null) {
  if (!server) return null;
  try {
    const url = new URL(raw);
    if (url.origin !== server) return null;
    const parts = url.pathname.split("/");
    if (parts[1] !== "w" || !parts[2] || parts[3] !== "m" || !parts[4]) return null;
    return {
      server,
      workspaceSlug: decodeURIComponent(parts[2]),
      mailboxSlug: decodeURIComponent(parts[4]),
    };
  } catch {
    return null;
  }
}
