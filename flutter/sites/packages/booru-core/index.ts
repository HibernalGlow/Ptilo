export function booruPage(page: unknown): number {
  const value = Number(page ?? 1);
  if (!Number.isSafeInteger(value) || value < 1) throw Error('Invalid page');
  return value;
}

export function booruPostId(id: unknown): string {
  const value = String(id ?? '').trim();
  if (!/^[1-9]\d*$/.test(value)) throw Error('Invalid post ID');
  return value;
}

export function booruArtist(tags: readonly string[]): string {
  return tags.map(tag => tag.trim()).find(tag => tag && !/^(?:unknown|artist_request|anonymous_artist)$/i.test(tag)) ?? '';
}

export function booruSemanticTitle(
  characters: readonly string[],
  copyrights: readonly string[],
): string {
  const clean = (raw: string) => raw.trim().replace(/_/g, ' ');
  const dedupe = (list: readonly string[]) => {
    const out: string[] = [];
    for (const raw of list) {
      const name = clean(raw);
      if (name && !out.some(v => v.toLowerCase() === name.toLowerCase())) {
        out.push(name);
        if (out.length === 2) break;
      }
    }
    return out;
  };
  const chars = dedupe(characters);
  const works = dedupe(copyrights);
  if (chars.length > 0) {
    const charPart = chars.join(', ');
    if (works.length > 0 && !charPart.toLowerCase().includes(works[0].toLowerCase())) {
      return `${charPart} · ${works[0]}`;
    }
    return charPart;
  }
  return works.join(', ');
}
