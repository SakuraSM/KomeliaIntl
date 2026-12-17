import { HarmonyDatabase } from '../local/HarmonyDatabase';
import { ReaderNote } from '../../model/ReaderSession';

export class ReaderNotes {
  static async list(namespace: string, bookId: string): Promise<ReaderNote[]> {
    const result = await HarmonyDatabase.query(
      'SELECT PAYLOAD FROM READER_NOTE WHERE NAMESPACE=? AND BOOK_ID=? ORDER BY CREATED DESC', [namespace, bookId]);
    const notes: ReaderNote[] = [];
    try {
      while (result.goToNextRow()) notes.push(JSON.parse(result.getString(0)) as ReaderNote);
      return notes;
    } finally { result.close(); }
  }

  static async save(namespace: string, bookId: string, note: ReaderNote): Promise<void> {
    await HarmonyDatabase.execute('INSERT OR REPLACE INTO READER_NOTE (NAMESPACE, BOOK_ID, CREATED, PAYLOAD) VALUES (?,?,?,?)',
      [namespace, bookId, note.created, JSON.stringify(note)]);
  }

  static async remove(namespace: string, bookId: string, created: number): Promise<void> {
    await HarmonyDatabase.execute('DELETE FROM READER_NOTE WHERE NAMESPACE=? AND BOOK_ID=? AND CREATED=?',
      [namespace, bookId, created]);
  }
}
