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
