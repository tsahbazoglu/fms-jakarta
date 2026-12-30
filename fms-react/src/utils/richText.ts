/**
 * Sanitizes simple FMS label HTML (<b>, <br/>, &nbsp;, <i>, etc.) by stripping
 * scripts, iframes, styles, and inline event handlers while preserving safe formatting.
 */
export function sanitizeFmsHtml(html: string): string {
  return html
    .replace(/<(script|iframe|object|embed|style)[^>]*>[\s\S]*?<\/\1>/gi, '')
    .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '');
}

export function containsFmsHtml(text: string): boolean {
  return /<[a-z][\s\S]*?>|&(?:nbsp|amp|lt|gt|quot|#\d+);/i.test(text);
}

export function stripFmsHtml(html: string): string {
  return html
    .replace(/<br\s*\/?>/gi, ' ')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/\s+/g, ' ')
    .trim();
}
