import { forwardRef, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { ClipboardEvent, TextareaHTMLAttributes } from 'react';
import type { ChecklistNoteItem, NoteRow, NoteType, SpecialNoteRow } from '../types';

const AutoGrowTextarea = forwardRef<
  HTMLTextAreaElement,
  TextareaHTMLAttributes<HTMLTextAreaElement>
>(function AutoGrowTextarea({ value, onChange, rows = 1, style, ...rest }, forwardedRef) {
  const innerRef = useRef<HTMLTextAreaElement | null>(null);

  const syncHeight = useCallback(() => {
    const el = innerRef.current;
    if (!el) return;
    const scroller = el.closest('.editor-scroll-area');
    const savedScrollTop = scroller ? scroller.scrollTop : 0;
    el.style.height = 'auto';
    el.style.height = `${el.scrollHeight}px`;
    if (scroller && scroller.scrollTop !== savedScrollTop) {
      scroller.scrollTop = savedScrollTop;
    }
  }, []);

  useLayoutEffect(() => {
    syncHeight();
  }, [value, syncHeight]);

  useEffect(() => {
    window.addEventListener('resize', syncHeight);
    return () => window.removeEventListener('resize', syncHeight);
  }, [syncHeight]);

  return (
    <textarea
      {...rest}
      ref={(el) => {
        innerRef.current = el;
        if (typeof forwardedRef === 'function') {
          forwardedRef(el);
        } else if (forwardedRef) {
          forwardedRef.current = el;
        }
      }}
      rows={rows}
      value={value}
      onChange={(e) => {
        onChange?.(e);
        requestAnimationFrame(syncHeight);
      }}
      style={{ overflow: 'hidden', resize: 'none', ...style }}
    />
  );
});

function parseExtraHeaders(body: string | undefined | null): string[] {
  const trimmed = (body ?? '').trim();
  if (!trimmed.startsWith('[')) return [];
  try {
    const parsed = JSON.parse(trimmed);
    return Array.isArray(parsed) ? parsed.map((h) => String(h ?? '')) : [];
  } catch {
    return [];
  }
}

function encodeExtraHeaders(headers: string[]): string {
  return headers.length === 0 ? '' : JSON.stringify(headers);
}

function sanitizePastedText(raw: string | undefined | null, collapseNewlines = false): string {
  const cleaned = (raw ?? '')
    .replace(/[\u200B-\u200F\u202A-\u202E\u2060\uFEFF]/g, '')
    .replace(/[\u00A0\u2007\u202F]/g, ' ')
    .replace(/\r\n?/g, '\n')
    .trim();
  return collapseNewlines ? cleaned.replace(/\s*\n+\s*/g, ' ') : cleaned;
}

function applyCleanPaste(
  e: ClipboardEvent<HTMLInputElement | HTMLTextAreaElement>,
  currentValue: string,
  applyValue: (next: string) => void,
  collapseNewlines = false,
) {
  const raw = e.clipboardData.getData('text/plain');
  if (!raw) return;
  e.preventDefault();
  const clean = sanitizePastedText(raw, collapseNewlines);
  const el = e.currentTarget;
  const start = el.selectionStart ?? currentValue.length;
  const end = el.selectionEnd ?? currentValue.length;
  const next = currentValue.slice(0, start) + clean + currentValue.slice(end);
  applyValue(next);
  requestAnimationFrame(() => {
    const pos = start + clean.length;
    el.setSelectionRange(pos, pos);
  });
}

function makeId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function CheckMarkSvg() {
  return (
    <svg className="check-svg" viewBox="0 0 24 24" aria-hidden="true">
      <path className="check-path" d="M4.5 12.5 9.5 17.5 19.5 6.5" />
    </svg>
  );
}

function SearchIconSvg() {
  return (
    <svg
      width="18"
      height="18"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.1"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <circle cx="11" cy="11" r="7" />
      <path d="m20 20-3.5-3.5" />
    </svg>
  );
}

function CopyRowSvg() {
  return (
    <svg
      width="12"
      height="12"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.1"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <rect x="9" y="9" width="11" height="11" rx="2" />
      <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
    </svg>
  );
}

interface NotesSectionProps {
  notes: NoteRow[];
  userId: string;
  onSaveNote: (note: NoteRow) => Promise<void>;
  onTogglePinned: (note: NoteRow) => Promise<void>;
  onReorderNotes: (reorderedGroup: NoteRow[]) => Promise<void>;
  onPreviewNotesOrder: (reorderedGroup: NoteRow[]) => void;
  onDragActiveChange: (active: boolean) => void;
  onDeleteNote: (noteId: string) => Promise<void>;
}

export function NotesSection({
  notes,
  userId,
  onSaveNote,
  onTogglePinned,
  onReorderNotes,
  onPreviewNotesOrder,
  onDragActiveChange,
  onDeleteNote,
}: NotesSectionProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [chooserOpen, setChooserOpen] = useState(false);
  const [editingNote, setEditingNote] = useState<NoteRow | null>(null);
  const [isNewNote, setIsNewNote] = useState(false);
  const [draggingId, setDraggingId] = useState<string | null>(null);
  const [elevatedId, setElevatedId] = useState<string | null>(null);
  const [dragOffsetY, setDragOffsetY] = useState(0);

  const noteCardRefs = useRef<Record<string, HTMLDivElement | null>>({});
  const prevTopsRef = useRef<Record<string, number>>({});
  const holdTimerRef = useRef<number | null>(null);
  const dragStateRef = useRef<{
    active: boolean;
    id: string;
    isPinned: boolean;
    startY: number;
    pointerId: number;
  } | null>(null);
  const suppressNextOpenRef = useRef(false);
  const notesRef = useRef<NoteRow[]>(notes);
  notesRef.current = notes;

  const isSearching = searchQuery.trim() !== '';

  const filteredNotes = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return notes;
    return notes.filter((note) => {
      const itemsText = Array.isArray(note.items) ? JSON.stringify(note.items).toLowerCase() : '';
      return (
        note.title.toLowerCase().includes(q) ||
        note.body.toLowerCase().includes(q) ||
        note.left_header.toLowerCase().includes(q) ||
        note.right_header.toLowerCase().includes(q) ||
        itemsText.includes(q)
      );
    });
  }, [notes, searchQuery]);

  const orderSignature = useMemo(() => filteredNotes.map((n) => n.id).join(','), [filteredNotes]);

  useLayoutEffect(() => {
    const newTops: Record<string, number> = {};
    for (const note of filteredNotes) {
      const el = noteCardRefs.current[note.id];
      if (!el) continue;
      const newTop = el.getBoundingClientRect().top;
      newTops[note.id] = newTop;

      if (draggingId === note.id) continue;
      const prevTop = prevTopsRef.current[note.id];
      if (prevTop !== undefined && Math.abs(prevTop - newTop) > 1) {
        const delta = prevTop - newTop;
        el.style.transition = 'none';
        el.style.transform = `translateY(${delta}px)`;
        el.getBoundingClientRect();
        el.style.transition = 'transform 220ms cubic-bezier(0.2, 0, 0, 1)';
        el.style.transform = '';
      }
    }
    prevTopsRef.current = newTops;
  }, [orderSignature, filteredNotes, draggingId]);

  function cancelHoldTimer() {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  }

  function handleNotePointerDown(e: React.PointerEvent<HTMLDivElement>, note: NoteRow) {
    if (isSearching || editingNote !== null) return;
    if ((e.target as HTMLElement).closest('button, input, textarea, .note-checklist-preview-row, .ledger-preview-row')) {
      return;
    }
    if (e.button !== 0) return;

    const cardEl = e.currentTarget;
    const pointerId = e.pointerId;
    const startY = e.clientY;
    cancelHoldTimer();

    dragStateRef.current = {
      active: false,
      id: note.id,
      isPinned: note.is_pinned,
      startY,
      pointerId,
    };

    holdTimerRef.current = window.setTimeout(() => {
      const current = dragStateRef.current;
      if (!current || current.id !== note.id) return;
      current.active = true;
      suppressNextOpenRef.current = true;
      onDragActiveChange(true);
      try {
        cardEl.setPointerCapture(pointerId);
      } catch {
        // Ignore if pointer already released
      }
      setDraggingId(note.id);
      setDragOffsetY(0);
    }, 160);
  }

  function handleNotePointerMove(e: React.PointerEvent<HTMLDivElement>, note: NoteRow) {
    const state = dragStateRef.current;
    if (!state || state.id !== note.id) return;

    if (!state.active) {
      if (Math.abs(e.clientY - state.startY) > 10) {
        cancelHoldTimer();
        dragStateRef.current = null;
      }
      return;
    }

    const deltaY = e.clientY - state.startY;
    setDragOffsetY(deltaY);

    const draggedEl = noteCardRefs.current[note.id];
    if (!draggedEl) return;
    const draggedRect = draggedEl.getBoundingClientRect();
    const draggedCenterY = draggedRect.top + draggedRect.height / 2;

    const currentGroup = notesRef.current.filter((n) => n.is_pinned === state.isPinned);
    const fromIdx = currentGroup.findIndex((n) => n.id === note.id);
    if (fromIdx === -1) return;

    for (let i = 0; i < currentGroup.length; i++) {
      if (i === fromIdx) continue;
      const candidate = currentGroup[i];
      const el = noteCardRefs.current[candidate.id];
      if (!el) continue;
      const rect = el.getBoundingClientRect();
      const crossedDown = i > fromIdx && draggedCenterY > rect.top + rect.height * 0.5;
      const crossedUp = i < fromIdx && draggedCenterY < rect.bottom - rect.height * 0.5;
      if (crossedDown || crossedUp) {
        const reordered = [...currentGroup];
        const [moved] = reordered.splice(fromIdx, 1);
        reordered.splice(i, 0, moved);
        onPreviewNotesOrder(reordered);

        const shift = rect.top - draggedRect.top;
        state.startY += shift;
        setDragOffsetY(e.clientY - state.startY);
        break;
      }
    }
  }

  function finishNoteDrag(e: React.PointerEvent<HTMLDivElement>) {
    cancelHoldTimer();
    const state = dragStateRef.current;
    dragStateRef.current = null;
    if (!state || !state.active) return;

    try {
      e.currentTarget.releasePointerCapture(state.pointerId);
    } catch {
      // Ignore
    }
    setDraggingId(null);
    setDragOffsetY(0);
    onDragActiveChange(false);
    const group = notesRef.current.filter((n) => n.is_pinned === state.isPinned);
    void onReorderNotes(group);
  }

  async function moveNoteInGroup(note: NoteRow, delta: number) {
    const group = notes.filter((n) => n.is_pinned === note.is_pinned);
    const idx = group.findIndex((n) => n.id === note.id);
    const target = idx + delta;
    if (idx === -1 || target < 0 || target >= group.length) return;

    setElevatedId(note.id);
    window.setTimeout(() => {
      setElevatedId((curr) => (curr === note.id ? null : curr));
    }, 320);

    const reordered = [...group];
    const [moved] = reordered.splice(idx, 1);
    reordered.splice(target, 0, moved);
    await onReorderNotes(reordered);
  }

  function openNewNote(noteType: NoteType) {
    setChooserOpen(false);
    const now = new Date().toISOString();
    const minOrder = notes
      .filter((n) => !n.is_pinned)
      .reduce((min, n) => Math.min(min, n.sort_order), 0);
    const initialItems =
      noteType === 'checklist'
        ? [{ id: makeId(), text: '', done: false }]
        : noteType === 'special'
          ? [{ id: makeId(), left: '', right: '', done: false }]
          : [];
    setIsNewNote(true);
    setEditingNote({
      id: makeId(),
      user_id: userId,
      note_type: noteType,
      title: '',
      body: '',
      items: initialItems,
      left_header: 'Topic / Item / Offer',
      right_header: 'Action / Time / Deadline',
      is_pinned: false,
      sort_order: minOrder - 1,
      created_at: now,
      updated_at: now,
    });
  }

  function openExistingNote(note: NoteRow) {
    if (suppressNextOpenRef.current) {
      suppressNextOpenRef.current = false;
      return;
    }
    setIsNewNote(false);
    setEditingNote(note);
  }

  return (
    <div className="notes-wrap">
      <div className="notes-toolbar">
        {searchOpen || searchQuery ? (
          <div className="notes-search-box">
            <input
              type="text"
              autoFocus
              className="notes-search-input"
              placeholder="Search notes..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Escape') {
                  setSearchQuery('');
                  setSearchOpen(false);
                }
              }}
            />
            <button
              type="button"
              className="notes-search-clear"
              onClick={() => {
                setSearchQuery('');
                setSearchOpen(false);
              }}
              aria-label="Close search"
            >
              ×
            </button>
          </div>
        ) : (
          <>
            <button
              type="button"
              className="add-btn notes-new-primary-btn"
              onClick={() => setChooserOpen(true)}
            >
              + New
            </button>
            <button
              type="button"
              className="notes-search-toggle-btn"
              onClick={() => setSearchOpen(true)}
              aria-label="Search notes"
              title="Search notes"
            >
              <SearchIconSvg />
            </button>
          </>
        )}
      </div>

      {filteredNotes.length === 0 ? (
        <div className="empty-card">
          <p style={{ margin: 0, fontWeight: 600 }}>
            {searchQuery.trim() ? 'No matching notes' : 'No notes yet'}
          </p>
        </div>
      ) : (
        <div className="notes-list">
          {filteredNotes.map((note, idx) => {
            const isDragging = !isSearching && draggingId === note.id;
            const isElevated = !isSearching && !isDragging && elevatedId === note.id;
            const canMoveUp =
              !isSearching && idx > 0 && filteredNotes[idx - 1].is_pinned === note.is_pinned;
            const canMoveDown =
              !isSearching &&
              idx < filteredNotes.length - 1 &&
              filteredNotes[idx + 1].is_pinned === note.is_pinned;
            return (
              <div
                key={note.id}
                ref={(el) => {
                  noteCardRefs.current[note.id] = el;
                }}
                className={`note-card ${note.is_pinned ? 'pinned' : ''} ${
                  isDragging ? 'dragging' : isElevated ? 'elevated' : ''
                }`}
                style={
                  isDragging
                    ? { transform: `translateY(${dragOffsetY}px) scale(1.02)` }
                    : undefined
                }
                onPointerDown={(e) => handleNotePointerDown(e, note)}
                onPointerMove={(e) => handleNotePointerMove(e, note)}
                onPointerUp={finishNoteDrag}
                onPointerCancel={finishNoteDrag}
                onClick={() => openExistingNote(note)}
              >
                <div className="note-card-header">
                  <h3 className={`note-card-title ${note.title ? '' : 'muted'}`}>
                    {note.title || 'Untitled'}
                  </h3>
                  {!isSearching && (
                    <div className="row-actions" onClick={(e) => e.stopPropagation()}>
                      <button
                        type="button"
                        className="icon-btn"
                        disabled={!canMoveUp}
                        onClick={() => void moveNoteInGroup(note, -1)}
                        aria-label="Move note up"
                      >
                        <svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor">
                          <path d="M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z" />
                        </svg>
                      </button>
                      <button
                        type="button"
                        className="icon-btn"
                        disabled={!canMoveDown}
                        onClick={() => void moveNoteInGroup(note, 1)}
                        aria-label="Move note down"
                      >
                        <svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor">
                          <path d="M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z" />
                        </svg>
                      </button>
                    </div>
                  )}
                  <button
                    type="button"
                    className={`note-pin-btn ${note.is_pinned ? 'active' : ''}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      void onTogglePinned(note);
                    }}
                  >
                    {note.is_pinned ? 'Pinned' : 'Pin'}
                  </button>
                  <button
                    type="button"
                    className="icon-btn danger"
                    onClick={(e) => {
                      e.stopPropagation();
                      void onDeleteNote(note.id);
                    }}
                    aria-label="Delete note"
                  >
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
                      <path d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z" />
                    </svg>
                  </button>
                </div>

                {note.note_type === 'checklist' && (
                  <div className="note-checklist-preview">
                    {((note.items || []) as ChecklistNoteItem[]).slice(0, 4).map((item) => (
                      <div
                        key={item.id}
                        className="note-checklist-preview-row"
                        onClick={(e) => {
                          e.stopPropagation();
                          const nextItems = ((note.items || []) as ChecklistNoteItem[]).map((it) =>
                            it.id === item.id ? { ...it, done: !it.done } : it,
                          );
                          void onSaveNote({
                            ...note,
                            items: nextItems,
                            updated_at: new Date().toISOString(),
                          });
                        }}
                      >
                        <span className={`mini-checkbox ${item.done ? 'checked' : ''}`}>
                          {item.done && <CheckMarkSvg />}
                        </span>
                        <span className={`note-preview-item-text ${item.done ? 'done' : ''}`}>
                          {item.text || 'Empty item'}
                        </span>
                      </div>
                    ))}
                    {Array.isArray(note.items) && note.items.length > 4 && (
                      <span className="note-more-hint">+{note.items.length - 4} more</span>
                    )}
                    {(!note.items || note.items.length === 0) && (
                      <span className="note-more-hint">Empty checklist</span>
                    )}
                  </div>
                )}

                {note.note_type === 'special' && (() => {
                  const extraHeaders = parseExtraHeaders(note.body);
                  const allHeaders = [note.left_header, note.right_header, ...extraHeaders];
                  const isMultiCol = allHeaders.length > 2;
                  const rows = (note.items || []) as SpecialNoteRow[];
                  const previewGridStyle = isMultiCol
                    ? { gridTemplateColumns: `repeat(${allHeaders.length}, minmax(130px, 1fr))` }
                    : undefined;
                  return (
                    <div className={`ledger-preview ${isMultiCol ? 'multi-col' : ''}`}>
                      <div className="ledger-preview-inner">
                        <div className="ledger-preview-header" style={previewGridStyle}>
                          {allHeaders.map((hdr, colIdx) => (
                            <div key={colIdx} className="ledger-cell header">
                              {hdr || `Column ${colIdx + 1}`}
                            </div>
                          ))}
                        </div>
                        {rows.slice(0, 4).map((row) => (
                          <div
                            key={row.id}
                            className={`ledger-preview-row ${row.done ? 'done' : ''}`}
                            style={previewGridStyle}
                            onClick={(e) => {
                              e.stopPropagation();
                              const nextRows = rows.map((r) =>
                                r.id === row.id ? { ...r, done: !r.done } : r,
                              );
                              void onSaveNote({
                                ...note,
                                items: nextRows,
                                updated_at: new Date().toISOString(),
                              });
                            }}
                          >
                            <div className="ledger-cell">{row.left || '—'}</div>
                            <div className={`ledger-cell ${!isMultiCol ? 'ledger-cell-right' : ''}`}>
                              <span>{row.right || '—'}</span>
                              {!isMultiCol && row.done && <span className="ledger-done-mark">✓</span>}
                            </div>
                            {extraHeaders.map((_, extraIdx) => {
                              const val = row.extras?.[extraIdx] ?? '';
                              const isLast = extraIdx === extraHeaders.length - 1;
                              return (
                                <div
                                  key={extraIdx}
                                  className={`ledger-cell ${isLast ? 'ledger-cell-right' : ''}`}
                                >
                                  <span>{val || '—'}</span>
                                  {isLast && row.done && <span className="ledger-done-mark">✓</span>}
                                </div>
                              );
                            })}
                          </div>
                        ))}
                      </div>
                      {Array.isArray(note.items) && note.items.length > 4 && (
                        <div className="ledger-more">+{note.items.length - 4} more rows</div>
                      )}
                    </div>
                  );
                })()}

                {note.note_type === 'normal' && (
                  <p className={`note-body-preview ${note.body ? '' : 'muted'}`}>
                    {note.body || 'Empty note'}
                  </p>
                )}
              </div>
            );
          })}
        </div>
      )}

      {chooserOpen && (
        <div className="modal-backdrop" onClick={() => setChooserOpen(false)}>
          <div className="modal-card chooser-modal" onClick={(e) => e.stopPropagation()}>
            <h2 className="modal-title">New Note</h2>
            <div className="chooser-list">
              <button
                type="button"
                className="chooser-option"
                onClick={() => openNewNote('checklist')}
              >
                <strong>Checklist Note</strong>
              </button>
              <button
                type="button"
                className="chooser-option"
                onClick={() => openNewNote('normal')}
              >
                <strong>Normal Note</strong>
              </button>
              <button
                type="button"
                className="chooser-option"
                onClick={() => openNewNote('special')}
              >
                <strong>Special Note (Column Style)</strong>
              </button>
            </div>
            <div className="modal-footer">
              <button type="button" className="text-btn" onClick={() => setChooserOpen(false)}>
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}

      {editingNote && (
        <NoteEditorModal
          initialNote={editingNote}
          isNew={isNewNote}
          onClose={() => setEditingNote(null)}
          onAutoSave={onSaveNote}
          onSave={async (updated) => {
            await onSaveNote(updated);
            setEditingNote(null);
          }}
          onDelete={async () => {
            await onDeleteNote(editingNote.id);
            setEditingNote(null);
          }}
        />
      )}
    </div>
  );
}

interface NoteEditorModalProps {
  initialNote: NoteRow;
  isNew: boolean;
  onClose: () => void;
  onAutoSave: (note: NoteRow) => Promise<void>;
  onSave: (note: NoteRow) => Promise<void>;
  onDelete?: () => Promise<void>;
}

function NoteEditorModal({
  initialNote,
  isNew,
  onClose,
  onAutoSave,
  onSave,
  onDelete,
}: NoteEditorModalProps) {
  const [title, setTitle] = useState(initialNote.title);
  const [body, setBody] = useState(initialNote.body);
  const [isPinned, setIsPinned] = useState(initialNote.is_pinned);
  const [leftHeader, setLeftHeader] = useState(initialNote.left_header || 'Topic / Item / Offer');
  const [rightHeader, setRightHeader] = useState(
    initialNote.right_header || 'Action / Time / Deadline',
  );
  const [extraHeaders, setExtraHeaders] = useState<string[]>(() =>
    initialNote.note_type === 'special' ? parseExtraHeaders(initialNote.body) : [],
  );
  const [checklistItems, setChecklistItems] = useState<ChecklistNoteItem[]>(() => {
    if (initialNote.note_type !== 'checklist') return [{ id: makeId(), text: '', done: false }];
    const raw = (initialNote.items || []) as ChecklistNoteItem[];
    return raw.length > 0 ? raw : [{ id: makeId(), text: '', done: false }];
  });
  const [specialRows, setSpecialRows] = useState<SpecialNoteRow[]>(() => {
    if (initialNote.note_type !== 'special') {
      return [{ id: makeId(), left: '', right: '', done: false }];
    }
    const raw = (initialNote.items || []) as SpecialNoteRow[];
    return raw.length > 0 ? raw : [{ id: makeId(), left: '', right: '', done: false }];
  });
  const [draftChecklistText, setDraftChecklistText] = useState('');
  const [saving, setSaving] = useState(false);

  const checklistInputRefs = useRef<Record<string, HTMLTextAreaElement | null>>({});
  const ledgerCellRefs = useRef<Record<string, HTMLTextAreaElement | null>>({});
  const [pendingFocusId, setPendingFocusId] = useState<string | null>(null);
  const [hasPersistedOnce, setHasPersistedOnce] = useState(!isNew);
  const skipAutoSaveRef = useRef(false);
  const isFirstRenderRef = useRef(true);

  useEffect(() => {
    if (!pendingFocusId) return;
    if (initialNote.note_type === 'checklist') {
      checklistInputRefs.current[pendingFocusId]?.focus();
    } else if (initialNote.note_type === 'special') {
      ledgerCellRefs.current[`${pendingFocusId}:0`]?.focus();
    }
    setPendingFocusId(null);
  }, [pendingFocusId, initialNote.note_type, checklistItems, specialRows]);

  const buildUpdatedNote = useCallback((): NoteRow => {
    const cleanedExtraHeaders =
      initialNote.note_type === 'special'
        ? extraHeaders.map((h, i) => sanitizePastedText(h, true) || `Column ${i + 3}`)
        : [];
    const nextItems =
      initialNote.note_type === 'checklist'
        ? checklistItems
            .map((item) => ({ ...item, text: sanitizePastedText(item.text, true) }))
            .filter((item, idx, arr) => item.text !== '' || arr.length === 1 || idx === 0)
        : initialNote.note_type === 'special'
          ? specialRows
              .map((row) => {
                const extras = cleanedExtraHeaders.map((_, idx) =>
                  sanitizePastedText(row.extras?.[idx] ?? ''),
                );
                const base: SpecialNoteRow = {
                  id: row.id,
                  left: sanitizePastedText(row.left),
                  right: sanitizePastedText(row.right),
                  done: row.done,
                };
                return extras.length > 0 ? { ...base, extras } : base;
              })
              .filter(
                (row, idx, arr) =>
                  row.left !== '' ||
                  row.right !== '' ||
                  (row.extras?.some((c) => c !== '') ?? false) ||
                  arr.length === 1 ||
                  idx === 0,
              )
          : [];

    return {
      ...initialNote,
      title: sanitizePastedText(title, true),
      body:
        initialNote.note_type === 'special'
          ? encodeExtraHeaders(cleanedExtraHeaders)
          : sanitizePastedText(body),
      items: nextItems,
      left_header: sanitizePastedText(leftHeader, true) || 'Topic / Item / Offer',
      right_header: sanitizePastedText(rightHeader, true) || 'Action / Time / Deadline',
      is_pinned: isPinned,
      updated_at: new Date().toISOString(),
    };
  }, [
    initialNote,
    title,
    body,
    checklistItems,
    specialRows,
    leftHeader,
    rightHeader,
    extraHeaders,
    isPinned,
  ]);

  const hasMeaningfulContent = useCallback(
    (note: NoteRow): boolean => {
      if (note.title !== '' || note.body !== '' || note.is_pinned) return true;
      if (note.note_type === 'checklist') {
        return (note.items as ChecklistNoteItem[]).some((it) => it.text !== '' || it.done);
      }
      if (note.note_type === 'special') {
        return (note.items as SpecialNoteRow[]).some(
          (r) =>
            r.left !== '' ||
            r.right !== '' ||
            (r.extras?.some((c) => c !== '') ?? false) ||
            r.done,
        );
      }
      return false;
    },
    [],
  );

  const flushAutoSave = useCallback(() => {
    if (skipAutoSaveRef.current) return;
    const updated = buildUpdatedNote();
    if (hasPersistedOnce || hasMeaningfulContent(updated)) {
      if (!hasPersistedOnce) setHasPersistedOnce(true);
      void onAutoSave(updated);
    }
  }, [buildUpdatedNote, hasPersistedOnce, hasMeaningfulContent, onAutoSave]);

  const flushRef = useRef(flushAutoSave);
  flushRef.current = flushAutoSave;

  useEffect(() => {
    if (isFirstRenderRef.current) {
      isFirstRenderRef.current = false;
      return;
    }
    const timer = window.setTimeout(() => {
      flushRef.current();
    }, 400);
    return () => window.clearTimeout(timer);
  }, [title, body, isPinned, leftHeader, rightHeader, extraHeaders, checklistItems, specialRows]);

  useEffect(() => {
    function handlePageHideOrUnload() {
      flushRef.current();
    }
    function handleVisibilityChange() {
      if (document.visibilityState === 'hidden') {
        flushRef.current();
      }
    }
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        flushRef.current();
        skipAutoSaveRef.current = true;
        onClose();
      }
    }
    window.addEventListener('beforeunload', handlePageHideOrUnload);
    window.addEventListener('pagehide', handlePageHideOrUnload);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('beforeunload', handlePageHideOrUnload);
      window.removeEventListener('pagehide', handlePageHideOrUnload);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [onClose]);

  async function handleSave() {
    skipAutoSaveRef.current = true;
    setSaving(true);
    try {
      await onSave(buildUpdatedNote());
    } finally {
      setSaving(false);
    }
  }

  function handleDismiss() {
    flushRef.current();
    skipAutoSaveRef.current = true;
    onClose();
  }

  function addSpecialRow() {
    const newRow: SpecialNoteRow = {
      id: makeId(),
      left: '',
      right: '',
      extras: extraHeaders.map(() => ''),
      done: false,
    };
    setSpecialRows((prev) => [...prev, newRow]);
    setPendingFocusId(newRow.id);
  }

  function duplicateSpecialRow(idx: number) {
    const src = specialRows[idx];
    if (!src) return;
    const copyRow: SpecialNoteRow = {
      id: makeId(),
      left: src.left,
      right: src.right,
      extras: src.extras ? [...src.extras] : undefined,
      done: false,
    };
    setSpecialRows((prev) => {
      const next = [...prev];
      next.splice(idx + 1, 0, copyRow);
      return next;
    });
    setPendingFocusId(copyRow.id);
  }

  function addSpecialColumn() {
    const colNum = extraHeaders.length + 3;
    setExtraHeaders((prev) => [...prev, `Column ${colNum}`]);
    setSpecialRows((prev) =>
      prev.map((row) => ({ ...row, extras: [...(row.extras ?? []), ''] })),
    );
  }

  function removeSpecialColumn(extraIdx: number) {
    setExtraHeaders((prev) => prev.filter((_, i) => i !== extraIdx));
    setSpecialRows((prev) =>
      prev.map((row) => ({
        ...row,
        extras: (row.extras ?? []).filter((_, i) => i !== extraIdx),
      })),
    );
  }

  function updateSpecialCell(rowId: string, colIdx: number, val: string) {
    setSpecialRows((prev) =>
      prev.map((row) => {
        if (row.id !== rowId) return row;
        if (colIdx === 0) return { ...row, left: val };
        if (colIdx === 1) return { ...row, right: val };
        const extraIdx = colIdx - 2;
        const nextExtras = extraHeaders.map((_, i) => row.extras?.[i] ?? '');
        nextExtras[extraIdx] = val;
        return { ...row, extras: nextExtras };
      }),
    );
  }

  function moveSpecialRow(idx: number, delta: number) {
    const target = idx + delta;
    if (target < 0 || target >= specialRows.length) return;
    setSpecialRows((prev) => {
      const next = [...prev];
      const [moved] = next.splice(idx, 1);
      next.splice(target, 0, moved);
      return next;
    });
  }

  const isMultiColumnSpecial = initialNote.note_type === 'special' && extraHeaders.length > 0;

  return (
    <div className="modal-backdrop" onClick={handleDismiss}>
      <div
        className={`modal-card editor-modal ${isMultiColumnSpecial ? 'wide' : ''}`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="editor-topbar">
          <button type="button" className="text-btn" onClick={handleDismiss}>
            Close
          </button>
          <div className="editor-topbar-actions">
            <button
              type="button"
              className={`note-pin-btn ${isPinned ? 'active' : ''}`}
              onClick={() => setIsPinned((prev) => !prev)}
            >
              {isPinned ? 'Pinned' : 'Pin'}
            </button>
            {onDelete && hasPersistedOnce && (
              <button
                type="button"
                className="text-btn danger"
                onClick={() => {
                  skipAutoSaveRef.current = true;
                  void onDelete();
                }}
              >
                Delete
              </button>
            )}
            <button
              type="button"
              className="add-btn"
              disabled={saving}
              onClick={() => void handleSave()}
            >
              {saving ? 'Saving...' : 'Save'}
            </button>
          </div>
        </div>

        <AutoGrowTextarea
          className="editor-title-input"
          placeholder="Title"
          value={title}
          onChange={(e) => setTitle(e.target.value.replace(/[\r\n]+/g, ' '))}
          onPaste={(e) => applyCleanPaste(e, title, setTitle, true)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
            }
          }}
        />

        <div className="editor-scroll-area">
        {initialNote.note_type === 'normal' && (
          <textarea
            className="editor-body-textarea"
            placeholder="Write your note..."
            rows={14}
            value={body}
            onChange={(e) => setBody(e.target.value)}
            onPaste={(e) => applyCleanPaste(e, body, setBody)}
          />
        )}

        {initialNote.note_type === 'checklist' && (
          <div className="editor-checklist">
            {checklistItems.map((item, idx) => (
              <div key={item.id} className="editor-checklist-row">
                <button
                  type="button"
                  className={`mini-checkbox ${item.done ? 'checked' : ''}`}
                  onClick={() =>
                    setChecklistItems((prev) =>
                      prev.map((it) => (it.id === item.id ? { ...it, done: !it.done } : it)),
                    )
                  }
                  aria-label="Toggle item"
                >
                  {item.done && <CheckMarkSvg />}
                </button>
                <AutoGrowTextarea
                  ref={(el) => {
                    checklistInputRefs.current[item.id] = el;
                  }}
                  className={`editor-checklist-input ${item.done ? 'done' : ''}`}
                  placeholder="List item..."
                  value={item.text}
                  onChange={(e) => {
                    const clean = e.target.value.replace(/[\r\n]+/g, ' ');
                    setChecklistItems((prev) =>
                      prev.map((it) => (it.id === item.id ? { ...it, text: clean } : it)),
                    );
                  }}
                  onPaste={(e) =>
                    applyCleanPaste(
                      e,
                      item.text,
                      (next) =>
                        setChecklistItems((prev) =>
                          prev.map((it) => (it.id === item.id ? { ...it, text: next } : it)),
                        ),
                      true,
                    )
                  }
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                      e.preventDefault();
                      const created: ChecklistNoteItem = { id: makeId(), text: '', done: false };
                      setChecklistItems((prev) => {
                        const copy = [...prev];
                        copy.splice(idx + 1, 0, created);
                        return copy;
                      });
                      setPendingFocusId(created.id);
                    }
                  }}
                />
                <button
                  type="button"
                  className="icon-btn danger"
                  onClick={() =>
                    setChecklistItems((prev) => {
                      const next = prev.filter((it) => it.id !== item.id);
                      return next.length > 0 ? next : [{ id: makeId(), text: '', done: false }];
                    })
                  }
                  aria-label="Remove item"
                >
                  ×
                </button>
              </div>
            ))}

            <form
              className="composer"
              style={{ marginTop: 6, marginBottom: 0, alignItems: 'flex-start' }}
              onSubmit={(e) => {
                e.preventDefault();
                const trimmed = draftChecklistText.trim();
                const created: ChecklistNoteItem = { id: makeId(), text: trimmed, done: false };
                setChecklistItems((prev) => [...prev, created]);
                setDraftChecklistText('');
                if (!trimmed) setPendingFocusId(created.id);
              }}
            >
              <AutoGrowTextarea
                placeholder="Add checklist item..."
                value={draftChecklistText}
                onChange={(e) => setDraftChecklistText(e.target.value.replace(/[\r\n]+/g, ' '))}
                onPaste={(e) => applyCleanPaste(e, draftChecklistText, setDraftChecklistText, true)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    const trimmed = draftChecklistText.trim();
                    if (trimmed) {
                      setChecklistItems((prev) => [
                        ...prev,
                        { id: makeId(), text: trimmed, done: false },
                      ]);
                      setDraftChecklistText('');
                    }
                  }
                }}
              />
              <button type="submit" className="add-btn">
                + Add
              </button>
            </form>
          </div>
        )}

        {initialNote.note_type === 'special' && (() => {
          const totalCols = 2 + extraHeaders.length;
          const isMultiCol = extraHeaders.length > 0;
          const gridStyle = isMultiCol
            ? { gridTemplateColumns: `28px repeat(${totalCols}, minmax(150px, 1fr)) 82px` }
            : undefined;
          return (
            <div className="ledger-editor-wrap">
              <div className={`ledger-table ${isMultiCol ? 'multi-col' : ''}`}>
                <div className="ledger-table-inner">
                  <div className="ledger-grid-row ledger-header-row" style={gridStyle}>
                    <div className="ledger-check-col" />
                    <div className="ledger-col">
                      <input
                        type="text"
                        className="ledger-header-input"
                        value={leftHeader}
                        onChange={(e) => setLeftHeader(e.target.value)}
                        onPaste={(e) => applyCleanPaste(e, leftHeader, setLeftHeader, true)}
                        placeholder="Column 1"
                      />
                    </div>
                    <div className="ledger-col">
                      <input
                        type="text"
                        className="ledger-header-input"
                        value={rightHeader}
                        onChange={(e) => setRightHeader(e.target.value)}
                        onPaste={(e) => applyCleanPaste(e, rightHeader, setRightHeader, true)}
                        placeholder="Column 2"
                      />
                    </div>
                    {extraHeaders.map((hdr, extraIdx) => (
                      <div key={extraIdx} className="ledger-col ledger-extra-header-cell">
                        <input
                          type="text"
                          className="ledger-header-input"
                          value={hdr}
                          onChange={(e) =>
                            setExtraHeaders((prev) =>
                              prev.map((h, i) => (i === extraIdx ? e.target.value : h)),
                            )
                          }
                          onPaste={(e) =>
                            applyCleanPaste(e, hdr, (next) =>
                              setExtraHeaders((prev) =>
                                prev.map((h, i) => (i === extraIdx ? next : h)),
                              ), true,
                            )
                          }
                          placeholder={`Column ${extraIdx + 3}`}
                        />
                        <button
                          type="button"
                          className="ledger-col-remove-btn"
                          onClick={() => removeSpecialColumn(extraIdx)}
                          aria-label="Remove column"
                          title="Remove column"
                        >
                          ×
                        </button>
                      </div>
                    ))}
                    <div className="ledger-actions-col" />
                  </div>

                  {specialRows.map((row, idx) => {
                    const rowValues = [
                      row.left,
                      row.right,
                      ...extraHeaders.map((_, i) => row.extras?.[i] ?? ''),
                    ];
                    return (
                      <div
                        key={row.id}
                        className={`ledger-grid-row ${row.done ? 'done' : ''}`}
                        style={gridStyle}
                      >
                        <div className="ledger-check-col">
                          <button
                            type="button"
                            className={`mini-checkbox ${row.done ? 'checked' : ''}`}
                            onClick={() =>
                              setSpecialRows((prev) =>
                                prev.map((r) => (r.id === row.id ? { ...r, done: !r.done } : r)),
                              )
                            }
                            aria-label="Toggle row done"
                          >
                            {row.done && <CheckMarkSvg />}
                          </button>
                        </div>

                        {rowValues.map((cellVal, colIdx) => (
                          <div key={colIdx} className="ledger-col">
                            <AutoGrowTextarea
                              ref={(el) => {
                                ledgerCellRefs.current[`${row.id}:${colIdx}`] = el;
                              }}
                              rows={2}
                              className={`ledger-cell-textarea ${colIdx > 0 ? 'secondary' : ''} ${row.done ? 'done' : ''}`}
                              placeholder={
                                colIdx === 0
                                  ? 'Topic / Item / Offer...'
                                  : colIdx === 1
                                    ? 'Action / Time / Deadline...'
                                    : `${extraHeaders[colIdx - 2] || `Column ${colIdx + 1}`}...`
                              }
                              value={cellVal}
                              onChange={(e) => updateSpecialCell(row.id, colIdx, e.target.value)}
                              onPaste={(e) =>
                                applyCleanPaste(e, cellVal, (next) =>
                                  updateSpecialCell(row.id, colIdx, next),
                                )
                              }
                              onKeyDown={(e) => {
                                if (e.key === 'Enter' && !e.shiftKey) {
                                  e.preventDefault();
                                  if (colIdx < totalCols - 1) {
                                    ledgerCellRefs.current[`${row.id}:${colIdx + 1}`]?.focus();
                                  } else if (idx === specialRows.length - 1) {
                                    addSpecialRow();
                                  } else {
                                    ledgerCellRefs.current[`${specialRows[idx + 1].id}:0`]?.focus();
                                  }
                                }
                              }}
                            />
                          </div>
                        ))}

                        <div className="ledger-actions-col">
                          <button
                            type="button"
                            className="ledger-mini-btn"
                            onClick={() => duplicateSpecialRow(idx)}
                            aria-label="Copy row below"
                            title="Copy row below"
                          >
                            <CopyRowSvg />
                          </button>
                          <button
                            type="button"
                            className="ledger-mini-btn"
                            disabled={idx === 0}
                            onClick={() => moveSpecialRow(idx, -1)}
                            aria-label="Move row up"
                            title="Move up"
                          >
                            ↑
                          </button>
                          <button
                            type="button"
                            className="ledger-mini-btn"
                            disabled={idx === specialRows.length - 1}
                            onClick={() => moveSpecialRow(idx, 1)}
                            aria-label="Move row down"
                            title="Move down"
                          >
                            ↓
                          </button>
                          <button
                            type="button"
                            className="ledger-mini-btn danger"
                            onClick={() =>
                              setSpecialRows((prev) => {
                                const next = prev.filter((r) => r.id !== row.id);
                                return next.length > 0
                                  ? next
                                  : [
                                      {
                                        id: makeId(),
                                        left: '',
                                        right: '',
                                        extras: extraHeaders.map(() => ''),
                                        done: false,
                                      },
                                    ];
                              })
                            }
                            aria-label="Delete row"
                            title="Delete row"
                          >
                            ×
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              <div className="ledger-footer-actions">
                <button type="button" className="ledger-add-row-btn" onClick={addSpecialRow}>
                  + Add Row
                </button>
                <button type="button" className="ledger-add-col-btn" onClick={addSpecialColumn}>
                  + Add Column
                </button>
              </div>
            </div>
          );
        })()}
        </div>
      </div>
    </div>
  );
}
