export function moveBook(ids: string[], from: number, to: number): string[] {
  if (from === to || from < 0 || to < 0 || from >= ids.length || to >= ids.length) return ids;
  const copy = ids.slice();
  const moved = copy.splice(from, 1);
  copy.splice(to, 0, moved[0]);
  return copy;
}

export function sameBooks(a: string[], b: string[]): boolean {
  return a.length === b.length && a.every((id: string, index: number) => id === b[index]);
}
