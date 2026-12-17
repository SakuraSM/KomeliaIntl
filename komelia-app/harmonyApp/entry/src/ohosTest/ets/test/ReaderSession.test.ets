import { chapterFootnotes } from '../../../main/ets/domain/service/EpubReadAloudContent';
import { moveBook, sameBooks } from '../../../main/ets/model/ReadListOrder';
import { describe, expect, it } from '@ohos/hypium';
import { chapterSnippet, JumpHistory, ReaderProgressGate, markParagraph, ReaderNote, readerBrightness } from '../../../main/ets/model/ReaderSession';

export default function readerSessionTest(): void {
  describe('ReaderSession', () => {
    it('expires after twelve distinct turns without counting redraws', 0, () => {
      const history = new JumpHistory();
      history.record({ index: 7, dom: 'original' });
      for (let i = 0; i < 12; i++) {
        expect(history.observe({ index: 3, dom: String(i) })).assertTrue();
        expect(history.observe({ index: 3, dom: String(i) })).assertTrue();
      }
      expect(history.target()?.dom).assertEqual('original');
      expect(history.observe({ index: 4, dom: '11' })).assertFalse();
      expect(history.target() === undefined).assertTrue();
    });
    it('retains only the most recent jump and respects dismissal', 0, () => {
      const history = new JumpHistory();
      history.record({ index: 3, dom: '' });
      history.record({ index: 0, dom: '' });
      expect(history.target()?.index).assertEqual(0);
      history.clear();
      expect(history.observe({ index: 5, dom: '' })).assertFalse();
    });
    it('preserves system brightness and clamps invalid overrides', 0, () => {
      expect(readerBrightness(-1)).assertEqual(-1);
      expect(readerBrightness(Number.NaN)).assertEqual(-1);
      expect(readerBrightness(0)).assertEqual(0.01);
      expect(readerBrightness(1.1)).assertEqual(1);
      expect(readerBrightness(0.42)).assertEqual(0.42);
    });
    it('searches literal text and retains nearby context', 0, () => {
      expect(chapterSnippet('第一章 EPUB [1]', ' epub ')).assertEqual('第一章 EPUB [1]');
      expect(chapterSnippet('abc', '.*')).assertEqual('');
      expect(chapterSnippet('abc', '  ')).assertEqual('');
      expect(chapterSnippet('起'.repeat(80) + '文字' + '终'.repeat(80), '文字'))
        .assertEqual('…' + '起'.repeat(36) + '文字' + '终'.repeat(48) + '…');
    });
    it('restores highlights only at the selected occurrence and chapter', 0, () => {
      const note: ReaderNote = { point: { index: 1, dom: 'anchor' }, chapter: 'Chapter', text: '',
        paragraph: 4, offset: 3, quote: '相同', style: 2, created: 7 };
      const spans = markParagraph('相同，相同。', 1, 4, [note]);
      expect(spans.length).assertEqual(3);
      expect(spans[0].value).assertEqual('相同，');
      expect(spans[1].style).assertEqual(2);
      expect(markParagraph('相同，新版。', 1, 4, [note])[0].style).assertEqual(-1);
      expect(markParagraph('相同，相同。', 2, 4, [note])[0].style).assertEqual(-1);
      expect(markParagraph('相同，相同。', 1, 3, [note])[0].style).assertEqual(-1);
    });
    it('does not duplicate paragraph text when highlights overlap', 0, () => {
      const spans = markParagraph('abcdef', 0, 0, [
        { point: { index: 0, dom: '' }, chapter: '', text: '', paragraph: 0, offset: 1, quote: 'bcd', created: 1 },
        { point: { index: 0, dom: '' }, chapter: '', text: '', paragraph: 0, offset: 2, quote: 'cde', created: 2 }
      ]);
      expect(spans.map(part => part.value).join('')).assertEqual('abcdef');
    });
    it('preserves original order for no-op, reversal and stale-list checks', 0, () => {
      const original = ['a', 'b', 'c'];
      const moved = moveBook(original, 0, 2);
      expect(sameBooks(original, ['a', 'b', 'c'])).assertTrue();
      expect(sameBooks(moved, ['b', 'c', 'a'])).assertTrue();
      expect(sameBooks(moveBook(moved, 2, 0), original)).assertTrue();
      expect(sameBooks(moveBook(original, 0, -1), original)).assertTrue();
      expect(sameBooks(original, ['a', 'b', 'c', 'd'])).assertFalse();
    });
    it('extracts semantic footnotes while excluding normal sidebars and scripts', 0, () => {
      const notes = chapterFootnotes('<aside>ignore</aside><aside epub:type="footnote">甲<script>ignore</script></aside>' +
        '<li role="doc-endnote">乙</li>');
      expect(notes.length).assertEqual(2);
      expect(notes[0]).assertEqual('甲');
      expect(notes[1]).assertEqual('乙');
    });
    it('waits for both pages and never writes on preload or repeated completion', 0, () => {
      const gate = new ReaderProgressGate();
      gate.rendered(2, true);
      expect(gate.take().length).assertEqual(0);
      gate.select([2, 3]);
      expect(gate.take().length).assertEqual(0);
      gate.rendered(3, false);
      expect(gate.take().length).assertEqual(0);
      gate.rendered(3, true);
      expect(gate.take().join(',')).assertEqual('2,3');
      gate.rendered(3, true);
      expect(gate.take().length).assertEqual(0);
    });
    it('ignores a late failed-page retry after navigation and forgets retired images', 0, () => {
      const gate = new ReaderProgressGate();
      gate.select([5]);
      gate.rendered(5, false);
      expect(gate.take().length).assertEqual(0);
      gate.select([4]);
      gate.rendered(5, true);
      expect(gate.take().length).assertEqual(0);
      gate.rendered(4, true);
      expect(gate.take()[0]).assertEqual(4);
      gate.rendered(5, false);
      gate.select([5]);
      expect(gate.take().length).assertEqual(0);
    });
  });
}
