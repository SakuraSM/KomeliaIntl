import { saveQuoteCard } from '../domain/service/QuoteCard';
import { AppPreferences } from '../persistence/AppPreferences';
import { markParagraph, MarkedText, ReaderNote, ReadingPoint } from '../model/ReaderSession';
import { ReaderNotes } from '../data/repository/ReaderNotes';
import { KomeliaColors } from '../core/design/KomeliaDesign';

@Component
export struct ReaderNotebook {
  namespace: string = '';
  bookId: string = '';
  chapter: string = '';
  point: ReadingPoint = { index: 0, dom: '' };
  close: () => void = () => {};
  jump: (point: ReadingPoint) => void = () => {};
  @State notes: ReaderNote[] = [];
  @Link draft: string;
  @Link quote: string;
  @Prop footnotes: string[];
  @State showFootnotes: boolean = false;
  @Prop chapterText: string;
  @State typography: boolean = false;
  @State indent: boolean = false;
  @State justify: boolean = false;
  @State spacing: number = 10;
  @State letters: number = 0;
  @State markStyle: number = 0;
  private paragraph: number = -1;
  private quoteOffset: number = -1;
  @State choosing: boolean = false;
  @State card: ReaderNote | undefined = undefined;
  @State exporting: boolean = false;
  @State query: string = '';
  @State editing: number = 0;
  @Link pending: boolean;
  @State failed: boolean = false;

  aboutToAppear(): void {
    this.load();
    this.loadTypography().catch(() => {});
  }

  private async loadTypography(): Promise<void> {
    this.indent = await AppPreferences.getBoolean('study.indent');
    this.justify = await AppPreferences.getBoolean('study.justify');
    this.spacing = await AppPreferences.getNumber('study.spacing', 10);
    this.letters = await AppPreferences.getNumber('study.letters', 0);
  }

  private async load(): Promise<void> {
    this.pending = true;
    try {
      this.notes = await ReaderNotes.list(this.namespace, this.bookId);
      this.failed = false;
    } catch (_) {
      this.failed = true;
    } finally {
      this.pending = false;
    }
  }

  private async write(remove: number = 0): Promise<void> {
    if (this.pending || (!remove && !this.draft.trim() && !this.quote.trim())) return;
    this.pending = true;
    try {
      if (remove) {
        await ReaderNotes.remove(this.namespace, this.bookId, remove);
      } else {
        const prior = this.notes.find((n: ReaderNote) => n.created === this.editing);
        const note: ReaderNote = {
          paragraph: prior?.paragraph ?? this.paragraph, offset: prior?.offset ?? this.quoteOffset, style: this.markStyle,
          point: prior?.point ?? this.point, chapter: prior?.chapter ?? this.chapter,
          created: prior?.created ?? Date.now(), text: this.draft.trim(), quote: this.quote
        };
        await ReaderNotes.save(this.namespace, this.bookId, note);
      }
      this.quote = '';
      this.draft = '';
      this.editing = 0;
      this.query = '';
      await this.load();
    } catch (_) {
      this.getUIContext().getPromptAction().showToast({ message: $r('app.string.reader_save_error') });
    } finally {
      this.pending = false;
    }
  }

  private confirmDelete(created: number): void {
    AlertDialog.show({
      message: $r('app.string.reader_note_delete'),
      primaryButton: { value: $r('app.string.cancel'), action: () => {} },
      secondaryButton: { value: $r('app.string.delete'), action: () => { this.write(created); } }
    });
  }

  private async exportCard(): Promise<void> {
    if (this.exporting) return;
    this.exporting = true;
    try {
      await saveQuoteCard(this.getUIContext());
      this.getUIContext().getPromptAction().showToast({ message: $r('app.string.reader_quote_saved') });
    } catch (_) {
      this.getUIContext().getPromptAction().showToast({ message: $r('app.string.reader_save_error') });
    } finally {
      this.exporting = false;
    }
  }

  private edit(note: ReaderNote): void {
    this.editing = note.created;
    this.draft = note.text;
    this.quote = note.quote || '';
    this.markStyle = note.style ?? 0;
    this.choosing = false;
  }

  @Builder
  private studyParagraph(text: string, index: number) {
    Text() {
      ForEach(markParagraph(text, this.point.index, index, this.notes), (part: MarkedText) => {
        if (part.style < 0) {
          Span(part.value)
        } else {
          Span(part.value)
            .textBackgroundStyle({ color: part.style === 0 ? '#66FACC15' : Color.Transparent })
            .decoration({ type: part.style === 0 ? TextDecorationType.None : TextDecorationType.Underline,
              color: $r('app.color.primary'), style: part.style === 2 ? TextDecorationStyle.WAVY : TextDecorationStyle.SOLID })
            .onClick(() => {
              const note = this.notes.find((n: ReaderNote) => n.created === part.created);
              if (note && !this.quote && !this.draft) this.edit(note);
            })
        }
      })
    }.fontSize(18).lineHeight(32).width('100%').copyOption(CopyOptions.InApp)
      .textIndent(this.indent ? '36fp' : 0).letterSpacing(this.letters)
      .textAlign(this.justify ? TextAlign.JUSTIFY : TextAlign.Start)
      .onTextSelectionChange((from: number, to: number) => {
        if (from >= 0 && to > from) {
          this.paragraph = index;
          this.quoteOffset = from;
          this.quote = text.slice(from, to);
        }
      })
  }

  @Builder
  private markButton(label: Resource, style: number) {
    Button(label).type(ButtonType.Normal).borderRadius(12)
      .backgroundColor(this.markStyle === style ? $r('app.color.primary_container') : Color.Transparent)
      .fontColor($r('app.color.on_surface')).onClick(() => { this.markStyle = style; })
  }

  build() {
    Column({ space: 8 }) {
      Row() {
        Text($r('app.string.reader_notes')).fontSize(20).layoutWeight(1)
        if (!this.choosing && !this.card && !this.showFootnotes) {
          Button($r('app.string.done')).enabled(!this.pending).onClick(this.close)
        }
      }.width('100%')
      if (this.showFootnotes) {
        List({ space: 14 }) {
          ForEach(this.footnotes, (text: string) => {
            ListItem() { Text(text).fontSize(16).lineHeight(26).copyOption(CopyOptions.LocalDevice) }
          }, (_text: string, index: number) => index.toString())
        }.layoutWeight(1).width('100%')
        Button($r('app.string.back')).onClick(() => { this.showFootnotes = false; })
      } else if (this.card) {
        Scroll() {
          Column({ space: 18 }) {
            Text(this.card.quote || this.card.text).fontSize(21).lineHeight(34).width('100%')
            if (this.card.quote && this.card.text) {
              Text(this.card.text).fontSize(16).width('100%')
            }
            Text(this.card.chapter).fontSize(14).fontColor($r('app.color.primary')).width('100%')
          }.id('komelia_quote_card').padding(28).width('100%').backgroundColor(KomeliaColors.surfaceHigh())
        }.layoutWeight(1)
        SaveButton().enabled(!this.exporting)
          .onClick((_event: ClickEvent, result: SaveButtonOnClickResult) => {
            if (result === SaveButtonOnClickResult.SUCCESS) this.exportCard();
          })
        Button($r('app.string.back')).onClick(() => { this.card = undefined; })
      } else if (this.choosing) {
        Row() {
          Text($r('app.string.reader_quote_pick')).layoutWeight(1)
          Button($r('app.string.study_type')).onClick(() => { this.typography = !this.typography; })
        }.width('100%')
        if (this.typography) {
          Row() {
            Text($r('app.string.reader_indent')).layoutWeight(1)
            Toggle({ type: ToggleType.Switch, isOn: this.indent }).onChange((v: boolean) => {
              this.indent = v; AppPreferences.putBoolean('study.indent', v);
            })
          }.width('100%')
          Row() {
            Text($r('app.string.reader_justify')).layoutWeight(1)
            Toggle({ type: ToggleType.Switch, isOn: this.justify }).onChange((v: boolean) => {
              this.justify = v; AppPreferences.putBoolean('study.justify', v);
            })
          }.width('100%')
          Row() {
            Text($r('app.string.reader_para'))
            Slider({ min: 0, max: 32, step: 2, value: this.spacing }).layoutWeight(1).onChange((v: number) => {
              this.spacing = v; AppPreferences.putNumber('study.spacing', v);
            })
          }.width('100%')
          Row() {
            Text($r('app.string.reader_letter'))
            Slider({ min: 0, max: 4, step: 0.5, value: this.letters }).layoutWeight(1).onChange((v: number) => {
              this.letters = v; AppPreferences.putNumber('study.letters', v);
            })
          }.width('100%')
        }
        List({ space: this.spacing }) {
          ForEach(this.chapterText.split('\n'), (text: string, index: number) => {
            ListItem() { this.studyParagraph(text, index) }
          }, (_text: string, index: number) => index.toString())
        }.layoutWeight(1).width('100%')
        Button($r('app.string.done')).onClick(() => { this.choosing = false; })
      } else if (this.failed) {
        Button($r('app.string.retry')).onClick(() => this.load())
      } else {
        if (this.quote) {
          Row() {
            this.markButton($r('app.string.reader_mark'), 0)
            this.markButton($r('app.string.reader_line'), 1)
            this.markButton($r('app.string.reader_wave'), 2)
          }
          Text(this.quote).fontColor($r('app.color.primary')).maxLines(3).copyOption(CopyOptions.LocalDevice)
        }
        TextArea({ placeholder: $r('app.string.reader_note_prompt'), text: this.draft })
          .height(88).maxLength(2000).enabled(!this.pending)
          .onChange((value: string) => { this.draft = value; })
        Flex({ wrap: FlexWrap.Wrap }) {
          if (this.footnotes.length > 0) {
            Button($r('app.string.reader_footnotes')).onClick(() => { this.showFootnotes = true; })
          }
          if (!this.editing && this.chapterText.length > 0) {
            Button($r('app.string.reader_quote')).enabled(!this.pending).onClick(() => { this.choosing = true; })
          }
          if (this.editing || this.draft.length || this.quote.length) {
            Button($r('app.string.cancel')).enabled(!this.pending).onClick(() => { this.editing = 0; this.draft = ''; this.quote = ''; })
          }
          Button(this.editing ? $r('app.string.save') : $r('app.string.reader_new_note'))
            .enabled(!this.pending && (this.draft.trim().length > 0 || this.quote.trim().length > 0)).onClick(() => this.write())
        }
        Search({ placeholder: $r('app.string.reader_note_find'), value: this.query })
          .onChange((value: string) => { this.query = value; })
        if (this.pending) {
          LoadingProgress().width(32).height(32)
        } else if (!this.notes.length) {
          Text($r('app.string.reader_no_notes'))
        }
        List({ space: 12 }) {
          ForEach(this.notes.filter((n: ReaderNote) =>
            (n.chapter + ' ' + n.text + ' ' + (n.quote || '')).toLowerCase().includes(this.query.trim().toLowerCase())),
            (note: ReaderNote) => {
              ListItem() {
                Column({ space: 6 }) {
                  Text(note.chapter).width('100%').fontSize(13)
                  if (note.quote) {
                    Text(note.quote).fontColor($r('app.color.primary')).width('100%')
                      .copyOption(CopyOptions.LocalDevice).onClick(() => this.jump(note.point))
                  }
                  Text(note.text).width('100%').copyOption(CopyOptions.LocalDevice).onClick(() => this.jump(note.point))
                  Flex({ wrap: FlexWrap.Wrap }) {
                    Button($r('app.string.reader_note_edit')).onClick(() => this.edit(note))
                    Button($r('app.string.reader_share')).onClick(() => { this.card = note; })
                    Button($r('app.string.delete')).onClick(() => this.confirmDelete(note.created))
                  }
                }.width('100%')
              }
            }, (n: ReaderNote) => n.created.toString() + ':' + n.text + ':' + (n.quote || '') + ':' + n.style)
        }.width('100%').layoutWeight(1).enabled(!this.pending && !this.editing && !this.draft.length && !this.quote.length)
      }
    }.width('100%').height('100%').padding(16).backgroundColor(KomeliaColors.surface())
      .hitTestBehavior(HitTestMode.Block)
  }
}
