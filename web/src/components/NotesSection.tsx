import { forwardRef, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { ClipboardEvent, TextareaHTMLAttributes } from 'react';
import { supabase } from '../lib/supabase';
import type { ChecklistNoteItem, NoteRow, NoteType, SpecialNoteRow, VoiceClipItem } from '../types';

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

function PlayIconSvg() {
  return (
    <svg width="11" height="11" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M8 5v14l11-7z" />
    </svg>
  );
}

function PauseIconSvg() {
  return (
    <svg width="11" height="11" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z" />
    </svg>
  );
}

function formatVoiceDuration(ms: number): string {
  const totalSec = Math.max(0, Math.floor((ms || 0) / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${min}:${String(sec).padStart(2, '0')}`;
}

function pickSupportedAudioMime(): string {
  if (typeof MediaRecorder === 'undefined' || typeof MediaRecorder.isTypeSupported !== 'function') {
    return 'audio/webm';
  }
  const candidates = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus'];
  for (const mime of candidates) {
    if (MediaRecorder.isTypeSupported(mime)) return mime;
  }
  return '';
}

function extForAudioMime(mime: string): string {
  const m = mime.toLowerCase();
  if (m.includes('mp4') || m.includes('m4a') || m.includes('aac')) return 'm4a';
  if (m.includes('ogg')) return 'ogg';
  if (m.includes('mpeg')) return 'mp3';
  if (m.includes('wav')) return 'wav';
  return 'webm';
}

interface VoicePlaybackSnapshot {
  playingClipId: string | null;
  loadingClipId: string | null;
  isPlaying: boolean;
  positionMs: number;
  durationMs: number;
  error: string | null;
}

interface NotesSectionProps {
  notes: NoteRow[];
  userId: string;
  onSaveNote: (note: NoteRow) => Promise<void>;
  onTogglePinned: (note: NoteRow) => Promise<void>;
  onSetNoteGroup: (note: NoteRow, groupName: string) => Promise<void>;
  onRenameNoteGroup: (oldName: string, newName: string) => Promise<void>;
  onClearNoteGroup: (groupName: string) => Promise<void>;
  onReorderNotes: (reorderedGroup: NoteRow[]) => Promise<void>;
  onPreviewNotesOrder: (reorderedGroup: NoteRow[]) => void;
  onDragActiveChange: (active: boolean) => void;
  onDeleteNote: (noteId: string) => Promise<void>;
}

function effectiveBucket(note: NoteRow): string {
  return note.is_pinned ? 'pinned:' : `unpinned:${(note.group_name ?? '').trim()}`;
}

export function NotesSection({
  notes,
  userId,
  onSaveNote,
  onTogglePinned,
  onSetNoteGroup,
  onRenameNoteGroup,
  onClearNoteGroup,
  onReorderNotes,
  onPreviewNotesOrder,
  onDragActiveChange,
  onDeleteNote,
}: NotesSectionProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [chooserOpen, setChooserOpen] = useState(false);
  const [pendingGroupForNewNote, setPendingGroupForNewNote] = useState('');
  const [editingNote, setEditingNote] = useState<NoteRow | null>(null);
  const [isNewNote, setIsNewNote] = useState(false);
  const [draggingId, setDraggingId] = useState<string | null>(null);
  const [elevatedId, setElevatedId] = useState<string | null>(null);
  const [dragOffsetY, setDragOffsetY] = useState(0);
  const [openMenuNoteId, setOpenMenuNoteId] = useState<string | null>(null);
  const [openGroupMenu, setOpenGroupMenu] = useState<string | null>(null);
  const [collapsedGroups, setCollapsedGroups] = useState<string[]>([]);
  const [groupingNote, setGroupingNote] = useState<NoteRow | null>(null);
  const [groupDraft, setGroupDraft] = useState('');
  const [renamingGroup, setRenamingGroup] = useState<string | null>(null);
  const [renameDraft, setRenameDraft] = useState('');
  const [voicePlayback, setVoicePlayback] = useState<VoicePlaybackSnapshot>({
    playingClipId: null,
    loadingClipId: null,
    isPlaying: false,
    positionMs: 0,
    durationMs: 0,
    error: null,
  });

  const noteCardRefs = useRef<Record<string, HTMLDivElement | null>>({});
  const prevTopsRef = useRef<Record<string, number>>({});
  const holdTimerRef = useRef<number | null>(null);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const localBlobUrlsRef = useRef<Record<string, string>>({});
  const signedUrlCacheRef = useRef<Record<string, { url: string; expiresAt: number }>>({});
  const dragStateRef = useRef<{
    active: boolean;
    id: string;
    bucketKey: string;
    startY: number;
    pointerId: number;
  } | null>(null);
  const suppressNextOpenRef = useRef(false);
  const notesRef = useRef<NoteRow[]>(notes);
  notesRef.current = notes;

  const stopVoicePlayback = useCallback(() => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current.src = '';
      audioRef.current = null;
    }
    setVoicePlayback({
      playingClipId: null,
      loadingClipId: null,
      isPlaying: false,
      positionMs: 0,
      durationMs: 0,
      error: null,
    });
  }, []);

  useEffect(() => {
    return () => {
      if (audioRef.current) {
        audioRef.current.pause();
        audioRef.current.src = '';
        audioRef.current = null;
      }
      for (const blobUrl of Object.values(localBlobUrlsRef.current)) {
        URL.revokeObjectURL(blobUrl);
      }
      localBlobUrlsRef.current = {};
    };
  }, []);

  const togglePlayVoiceClip = useCallback(async (clip: VoiceClipItem) => {
    const existingAudio = audioRef.current;
    if (voicePlayback.playingClipId === clip.id && existingAudio) {
      if (!existingAudio.paused) {
        existingAudio.pause();
        setVoicePlayback((prev) => ({
          ...prev,
          isPlaying: false,
          positionMs: Math.round(existingAudio.currentTime * 1000),
        }));
      } else {
        try {
          await existingAudio.play();
          setVoicePlayback((prev) => ({ ...prev, isPlaying: true, error: null }));
        } catch {
          setVoicePlayback((prev) => ({ ...prev, isPlaying: false, error: 'Unable to play audio' }));
        }
      }
      return;
    }

    stopVoicePlayback();
    setVoicePlayback({
      playingClipId: null,
      loadingClipId: clip.id,
      isPlaying: false,
      positionMs: 0,
      durationMs: clip.duration_ms || 0,
      error: null,
    });

    let srcUrl = localBlobUrlsRef.current[clip.id] ?? '';
    if (!srcUrl) {
      if (!clip.storage_path) {
        setVoicePlayback({
          playingClipId: null,
          loadingClipId: null,
          isPlaying: false,
          positionMs: 0,
          durationMs: 0,
          error: 'Uploading audio...',
        });
        return;
      }
      const cached = signedUrlCacheRef.current[clip.storage_path];
      if (cached && cached.expiresAt > Date.now()) {
        srcUrl = cached.url;
      } else {
        const { data, error } = await supabase.storage
          .from('voice-notes')
          .createSignedUrl(clip.storage_path, 3600);
        if (error || !data?.signedUrl) {
          setVoicePlayback({
            playingClipId: null,
            loadingClipId: null,
            isPlaying: false,
            positionMs: 0,
            durationMs: 0,
            error: 'Unable to load audio',
          });
          return;
        }
        srcUrl = data.signedUrl;
        signedUrlCacheRef.current[clip.storage_path] = {
          url: srcUrl,
          expiresAt: Date.now() + 45 * 60 * 1000,
        };
      }
    }

    const audio = new Audio(srcUrl);
    audioRef.current = audio;

    audio.addEventListener('loadedmetadata', () => {
      if (audioRef.current !== audio) return;
      const metaMs = Number.isFinite(audio.duration) ? Math.round(audio.duration * 1000) : 0;
      if (metaMs > 0) {
        setVoicePlayback((prev) => ({
          ...prev,
          durationMs: Math.max(prev.durationMs, metaMs),
        }));
      }
    });
    audio.addEventListener('timeupdate', () => {
      if (audioRef.current !== audio) return;
      setVoicePlayback((prev) => ({
        ...prev,
        positionMs: Math.round(audio.currentTime * 1000),
      }));
    });
    audio.addEventListener('ended', () => {
      if (audioRef.current !== audio) return;
      audioRef.current = null;
      setVoicePlayback({
        playingClipId: null,
        loadingClipId: null,
        isPlaying: false,
        positionMs: 0,
        durationMs: 0,
        error: null,
      });
    });
    audio.addEventListener('error', () => {
      if (audioRef.current !== audio) return;
      audioRef.current = null;
      setVoicePlayback({
        playingClipId: null,
        loadingClipId: null,
        isPlaying: false,
        positionMs: 0,
        durationMs: 0,
        error: 'Playback error',
      });
    });

    try {
      await audio.play();
      if (audioRef.current === audio) {
        setVoicePlayback({
          playingClipId: clip.id,
          loadingClipId: null,
          isPlaying: true,
          positionMs: 0,
          durationMs: clip.duration_ms || 0,
          error: null,
        });
      }
    } catch {
      if (audioRef.current === audio) {
        audioRef.current = null;
      }
      setVoicePlayback({
        playingClipId: null,
        loadingClipId: null,
        isPlaying: false,
        positionMs: 0,
        durationMs: 0,
        error: 'Unable to play audio',
      });
    }
  }, [voicePlayback.playingClipId, stopVoicePlayback]);

  const registerLocalClipBlob = useCallback((clipId: string, blob: Blob) => {
    const prev = localBlobUrlsRef.current[clipId];
    if (prev) URL.revokeObjectURL(prev);
    localBlobUrlsRef.current[clipId] = URL.createObjectURL(blob);
  }, []);

  const cleanupDeletedClip = useCallback((clip: VoiceClipItem) => {
    if (voicePlayback.playingClipId === clip.id || voicePlayback.loadingClipId === clip.id) {
      stopVoicePlayback();
    }
    const localUrl = localBlobUrlsRef.current[clip.id];
    if (localUrl) {
      URL.revokeObjectURL(localUrl);
      delete localBlobUrlsRef.current[clip.id];
    }
    if (clip.storage_path) {
      delete signedUrlCacheRef.current[clip.storage_path];
      void supabase.storage.from('voice-notes').remove([clip.storage_path]);
    }
  }, [voicePlayback.playingClipId, voicePlayback.loadingClipId, stopVoicePlayback]);

  useEffect(() => {
    if (openMenuNoteId === null && openGroupMenu === null) return;
    function handleDocPointerDown(e: PointerEvent) {
      if ((e.target as HTMLElement).closest('.note-menu-anchor')) return;
      setOpenMenuNoteId(null);
      setOpenGroupMenu(null);
    }
    document.addEventListener('pointerdown', handleDocPointerDown);
    return () => document.removeEventListener('pointerdown', handleDocPointerDown);
  }, [openMenuNoteId, openGroupMenu]);

  const isSearching = searchQuery.trim() !== '';

  const existingGroups = useMemo(() => {
    const seen = new Set<string>();
    const result: string[] = [];
    for (const note of notes) {
      const g = (note.group_name ?? '').trim();
      if (g && !seen.has(g)) {
        seen.add(g);
        result.push(g);
      }
    }
    return result;
  }, [notes]);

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
        itemsText.includes(q) ||
        (note.group_name ?? '').toLowerCase().includes(q)
      );
    });
  }, [notes, searchQuery]);

  const pinnedNotes = useMemo(() => notes.filter((n) => n.is_pinned), [notes]);
  const unpinnedNotes = useMemo(() => notes.filter((n) => !n.is_pinned), [notes]);
  const unpinnedGroups = useMemo(() => {
    const seen = new Set<string>();
    const result: string[] = [];
    for (const note of unpinnedNotes) {
      const g = (note.group_name ?? '').trim();
      if (g && !seen.has(g)) {
        seen.add(g);
        result.push(g);
      }
    }
    return result;
  }, [unpinnedNotes]);
  const ungroupedNotes = useMemo(
    () => unpinnedNotes.filter((n) => !(n.group_name ?? '').trim()),
    [unpinnedNotes],
  );

  const visibleOrderSignature = useMemo(() => {
    if (isSearching) return filteredNotes.map((n) => n.id).join(',');
    const ids: string[] = pinnedNotes.map((n) => n.id);
    for (const group of unpinnedGroups) {
      if (!collapsedGroups.includes(group)) {
        for (const n of unpinnedNotes) {
          if ((n.group_name ?? '').trim() === group) ids.push(n.id);
        }
      }
    }
    for (const n of ungroupedNotes) ids.push(n.id);
    return ids.join(',');
  }, [isSearching, filteredNotes, pinnedNotes, unpinnedGroups, unpinnedNotes, ungroupedNotes, collapsedGroups]);

  useLayoutEffect(() => {
    const newTops: Record<string, number> = {};
    const visibleNotes = isSearching
      ? filteredNotes
      : [
          ...pinnedNotes,
          ...unpinnedGroups.flatMap((g) =>
            collapsedGroups.includes(g)
              ? []
              : unpinnedNotes.filter((n) => (n.group_name ?? '').trim() === g),
          ),
          ...ungroupedNotes,
        ];
    for (const note of visibleNotes) {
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
  }, [
    visibleOrderSignature,
    isSearching,
    filteredNotes,
    pinnedNotes,
    unpinnedGroups,
    unpinnedNotes,
    ungroupedNotes,
    collapsedGroups,
    draggingId,
  ]);

  function cancelHoldTimer() {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  }

  function handleNotePointerDown(e: React.PointerEvent<HTMLDivElement>, note: NoteRow) {
    if (isSearching || editingNote !== null || openMenuNoteId !== null) return;
    if (
      (e.target as HTMLElement).closest(
        'button, input, textarea, .note-checklist-preview-row, .ledger-preview-row, .voice-preview-row, .note-menu-anchor',
      )
    ) {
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
      bucketKey: effectiveBucket(note),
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

    const currentGroup = notesRef.current.filter((n) => effectiveBucket(n) === state.bucketKey);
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
    const group = notesRef.current.filter((n) => effectiveBucket(n) === state.bucketKey);
    void onReorderNotes(group);
  }

  async function reorderBucketToIndex(
    note: NoteRow,
    getTargetIndex: (idx: number, len: number) => number,
  ) {
    const bucket = effectiveBucket(note);
    const group = notes.filter((n) => effectiveBucket(n) === bucket);
    const idx = group.findIndex((n) => n.id === note.id);
    if (idx === -1) return;
    const target = getTargetIndex(idx, group.length);
    if (target < 0 || target >= group.length || target === idx) return;

    setElevatedId(note.id);
    window.setTimeout(() => {
      setElevatedId((curr) => (curr === note.id ? null : curr));
    }, 320);

    const reordered = [...group];
    const [moved] = reordered.splice(idx, 1);
    reordered.splice(target, 0, moved);
    await onReorderNotes(reordered);
  }

  async function moveNoteInGroup(note: NoteRow, delta: number) {
    await reorderBucketToIndex(note, (idx) => idx + delta);
  }

  function openNewNote(noteType: NoteType) {
    const targetGroup = pendingGroupForNewNote.trim();
    setChooserOpen(false);
    setPendingGroupForNewNote('');
    if (targetGroup) {
      setCollapsedGroups((prev) => prev.filter((g) => g !== targetGroup));
    }
    const now = new Date().toISOString();
    const minOrder = notes
      .filter((n) => !n.is_pinned && (n.group_name ?? '').trim() === targetGroup)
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
      group_name: targetGroup,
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
    setOpenMenuNoteId(null);
    setOpenGroupMenu(null);
    setIsNewNote(false);
    setEditingNote(note);
  }

  function renderNoteCard(note: NoteRow, idx: number, bucketLength: number) {
    const isDragging = !isSearching && draggingId === note.id;
    const isElevated = !isSearching && !isDragging && elevatedId === note.id;
    const menuOpen = openMenuNoteId === note.id;
    const canMoveUp = !isSearching && idx > 0;
    const canMoveDown = !isSearching && idx < bucketLength - 1;
    const currentGroup = (note.group_name ?? '').trim();

    return (
      <div
        key={note.id}
        ref={(el) => {
          noteCardRefs.current[note.id] = el;
        }}
        className={`note-card ${note.is_pinned ? 'pinned' : ''} ${
          isDragging ? 'dragging' : isElevated ? 'elevated' : ''
        } ${menuOpen ? 'menu-open' : ''}`}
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
          <div className="note-menu-anchor" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              className="icon-btn"
              onClick={() => {
                setOpenGroupMenu(null);
                setOpenMenuNoteId((curr) => (curr === note.id ? null : note.id));
              }}
              aria-label="Note options"
              aria-expanded={menuOpen}
            >
              <svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor">
                <path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z" />
              </svg>
            </button>
            {menuOpen && (
              <div className="note-menu-dropdown" role="menu">
                <button
                  type="button"
                  role="menuitem"
                  className={`note-menu-item ${note.is_pinned ? 'primary' : ''}`}
                  onClick={() => {
                    setOpenMenuNoteId(null);
                    void onTogglePinned(note);
                  }}
                >
                  {note.is_pinned ? 'Unpin' : 'Pin'}
                </button>
                {canMoveUp && (
                  <button
                    type="button"
                    role="menuitem"
                    className="note-menu-item"
                    onClick={() => {
                      setOpenMenuNoteId(null);
                      void reorderBucketToIndex(note, () => 0);
                    }}
                  >
                    Move to top
                  </button>
                )}
                {canMoveDown && (
                  <button
                    type="button"
                    role="menuitem"
                    className="note-menu-item"
                    onClick={() => {
                      setOpenMenuNoteId(null);
                      void reorderBucketToIndex(note, (_, len) => len - 1);
                    }}
                  >
                    Move to bottom
                  </button>
                )}
                <button
                  type="button"
                  role="menuitem"
                  className="note-menu-item"
                  onClick={() => {
                    setOpenMenuNoteId(null);
                    setGroupDraft('');
                    setGroupingNote(note);
                  }}
                >
                  {currentGroup ? 'Move to group' : 'Add to group'}
                </button>
                {currentGroup && (
                  <button
                    type="button"
                    role="menuitem"
                    className="note-menu-item muted"
                    onClick={() => {
                      setOpenMenuNoteId(null);
                      void onSetNoteGroup(note, '');
                    }}
                  >
                    Remove from group
                  </button>
                )}
                <button
                  type="button"
                  role="menuitem"
                  className="note-menu-item danger"
                  onClick={() => {
                    setOpenMenuNoteId(null);
                    void onDeleteNote(note.id);
                  }}
                >
                  Delete
                </button>
              </div>
            )}
          </div>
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

        {note.note_type === 'voice' && (() => {
          const clips = (note.items || []) as VoiceClipItem[];
          if (clips.length === 0) {
            return <p className="note-body-preview muted">No recordings yet</p>;
          }
          return (
            <div className="voice-preview-list">
              {clips.slice(0, 4).map((clip) => {
                const isCurrent = voicePlayback.playingClipId === clip.id;
                const isPlaying = isCurrent && voicePlayback.isPlaying;
                const isLoading = voicePlayback.loadingClipId === clip.id;
                const totalMs = isCurrent && voicePlayback.durationMs > 0
                  ? voicePlayback.durationMs
                  : clip.duration_ms;
                return (
                  <div
                    key={clip.id}
                    className={`voice-preview-row ${isCurrent ? 'active' : ''}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      void togglePlayVoiceClip(clip);
                    }}
                  >
                    <button
                      type="button"
                      className={`voice-play-btn ${isCurrent ? 'active' : ''}`}
                      aria-label={isPlaying ? 'Pause voice clip' : 'Play voice clip'}
                    >
                      {isLoading ? '…' : isPlaying ? <PauseIconSvg /> : <PlayIconSvg />}
                    </button>
                    <span className={`voice-preview-label ${clip.label ? '' : 'muted'}`}>
                      {clip.label || 'Voice clip'}
                    </span>
                    <span className={`voice-duration ${isCurrent ? 'active' : ''}`}>
                      {isCurrent
                        ? `${formatVoiceDuration(voicePlayback.positionMs)} / ${formatVoiceDuration(totalMs)}`
                        : formatVoiceDuration(totalMs)}
                    </span>
                  </div>
                );
              })}
              {clips.length > 4 && (
                <span className="note-more-hint">+{clips.length - 4} more</span>
              )}
            </div>
          );
        })()}
      </div>
    );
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
              onClick={() => {
                setPendingGroupForNewNote('');
                setChooserOpen(true);
              }}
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

      {isSearching ? (
        filteredNotes.length === 0 ? (
          <div className="empty-card">
            <p style={{ margin: 0, fontWeight: 600 }}>No matching notes</p>
          </div>
        ) : (
          <div className="notes-list">
            {filteredNotes.map((note, idx) => renderNoteCard(note, idx, filteredNotes.length))}
          </div>
        )
      ) : notes.length === 0 ? (
        <div className="empty-card">
          <p style={{ margin: 0, fontWeight: 600 }}>No notes yet</p>
        </div>
      ) : (
        <div className="notes-list">
          {pinnedNotes.map((note, idx) => renderNoteCard(note, idx, pinnedNotes.length))}

          {unpinnedGroups.map((groupName) => {
            const groupItems = unpinnedNotes.filter(
              (n) => (n.group_name ?? '').trim() === groupName,
            );
            const isCollapsed = collapsedGroups.includes(groupName);
            const groupMenuOpen = openGroupMenu === groupName;
            return (
              <div key={`group_${groupName}`} className="note-group-section">
                <div className={`note-group-header ${groupMenuOpen ? 'menu-open' : ''}`}>
                  <button
                    type="button"
                    className="note-group-toggle"
                    onClick={() =>
                      setCollapsedGroups((prev) =>
                        isCollapsed ? prev.filter((g) => g !== groupName) : [...prev, groupName],
                      )
                    }
                    aria-expanded={!isCollapsed}
                  >
                    <svg
                      width="16"
                      height="16"
                      viewBox="0 0 24 24"
                      fill="currentColor"
                      aria-hidden="true"
                    >
                      {isCollapsed ? (
                        <path d="M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z" />
                      ) : (
                        <path d="M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z" />
                      )}
                    </svg>
                    <span>
                      {groupName} ({groupItems.length})
                    </span>
                  </button>

                  <div className="note-menu-anchor">
                    <button
                      type="button"
                      className="icon-btn"
                      onClick={() => {
                        setOpenMenuNoteId(null);
                        setOpenGroupMenu((curr) => (curr === groupName ? null : groupName));
                      }}
                      aria-label="Group options"
                      aria-expanded={groupMenuOpen}
                    >
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
                        <path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z" />
                      </svg>
                    </button>
                    {groupMenuOpen && (
                      <div className="note-menu-dropdown" role="menu">
                        <button
                          type="button"
                          role="menuitem"
                          className="note-menu-item primary"
                          onClick={() => {
                            setOpenGroupMenu(null);
                            setPendingGroupForNewNote(groupName);
                            setChooserOpen(true);
                          }}
                        >
                          + New note
                        </button>
                        <button
                          type="button"
                          role="menuitem"
                          className="note-menu-item"
                          onClick={() => {
                            setOpenGroupMenu(null);
                            setRenameDraft(groupName);
                            setRenamingGroup(groupName);
                          }}
                        >
                          Rename group
                        </button>
                        <button
                          type="button"
                          role="menuitem"
                          className="note-menu-item danger"
                          onClick={() => {
                            setOpenGroupMenu(null);
                            setCollapsedGroups((prev) => prev.filter((g) => g !== groupName));
                            void onClearNoteGroup(groupName);
                          }}
                        >
                          Ungroup all
                        </button>
                      </div>
                    )}
                  </div>
                </div>

                {!isCollapsed &&
                  groupItems.map((note, idx) => renderNoteCard(note, idx, groupItems.length))}
              </div>
            );
          })}

          {ungroupedNotes.map((note, idx) => renderNoteCard(note, idx, ungroupedNotes.length))}
        </div>
      )}

      {chooserOpen && (
        <div
          className="modal-backdrop"
          onClick={() => {
            setChooserOpen(false);
            setPendingGroupForNewNote('');
          }}
        >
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
              <button
                type="button"
                className="chooser-option"
                onClick={() => openNewNote('voice')}
              >
                <strong>Voice Note</strong>
              </button>
            </div>
            <div className="modal-footer">
              <button
                type="button"
                className="text-btn"
                onClick={() => {
                  setChooserOpen(false);
                  setPendingGroupForNewNote('');
                }}
              >
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}

      {groupingNote && (
        <div className="modal-backdrop" onClick={() => setGroupingNote(null)}>
          <div className="modal-card chooser-modal" onClick={(e) => e.stopPropagation()}>
            <h2 className="modal-title">
              {(groupingNote.group_name ?? '').trim() ? 'Move to group' : 'Add to group'}
            </h2>
            <form
              className="note-group-form"
              onSubmit={(e) => {
                e.preventDefault();
                const clean = groupDraft.trim();
                if (!clean) return;
                setCollapsedGroups((prev) => prev.filter((g) => g !== clean));
                void onSetNoteGroup(groupingNote, clean);
                setGroupingNote(null);
              }}
            >
              <input
                type="text"
                autoFocus
                className="note-group-input"
                placeholder="New group"
                value={groupDraft}
                onChange={(e) => setGroupDraft(e.target.value)}
              />
              <button
                type="submit"
                className="btn-save"
                disabled={!groupDraft.trim()}
              >
                Add
              </button>
            </form>
            {existingGroups.filter((g) => g !== (groupingNote.group_name ?? '').trim()).length > 0 && (
              <div className="chooser-list note-group-list">
                {existingGroups
                  .filter((g) => g !== (groupingNote.group_name ?? '').trim())
                  .map((group) => (
                    <button
                      key={group}
                      type="button"
                      className="chooser-option"
                      onClick={() => {
                        setCollapsedGroups((prev) => prev.filter((g) => g !== group));
                        void onSetNoteGroup(groupingNote, group);
                        setGroupingNote(null);
                      }}
                    >
                      <strong>{group}</strong>
                    </button>
                  ))}
              </div>
            )}
            {(groupingNote.group_name ?? '').trim() && (
              <button
                type="button"
                className="note-group-remove-btn"
                onClick={() => {
                  void onSetNoteGroup(groupingNote, '');
                  setGroupingNote(null);
                }}
              >
                Remove from {(groupingNote.group_name ?? '').trim()}
              </button>
            )}
            <div className="modal-footer">
              <button type="button" className="text-btn" onClick={() => setGroupingNote(null)}>
                Cancel
              </button>
            </div>
          </div>
        </div>
      )}

      {renamingGroup && (
        <div className="modal-backdrop" onClick={() => setRenamingGroup(null)}>
          <div className="modal-card chooser-modal" onClick={(e) => e.stopPropagation()}>
            <h2 className="modal-title">Rename group</h2>
            <form
              onSubmit={(e) => {
                e.preventDefault();
                const clean = renameDraft.trim();
                if (!clean || clean === renamingGroup) {
                  setRenamingGroup(null);
                  return;
                }
                setCollapsedGroups((prev) =>
                  prev.includes(renamingGroup)
                    ? [...prev.filter((g) => g !== renamingGroup), clean]
                    : prev,
                );
                void onRenameNoteGroup(renamingGroup, clean);
                setRenamingGroup(null);
              }}
            >
              <input
                type="text"
                autoFocus
                className="note-group-input"
                style={{ width: '100%', boxSizing: 'border-box' }}
                placeholder="Group name"
                value={renameDraft}
                onChange={(e) => setRenameDraft(e.target.value)}
              />
              <div className="modal-footer">
                <button type="button" className="text-btn" onClick={() => setRenamingGroup(null)}>
                  Cancel
                </button>
                <button type="submit" className="btn-save" disabled={!renameDraft.trim()}>
                  Save
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {editingNote && (
        <NoteEditorModal
          initialNote={editingNote}
          isNew={isNewNote}
          voicePlayback={voicePlayback}
          onTogglePlayVoiceClip={togglePlayVoiceClip}
          onStopVoicePlayback={stopVoicePlayback}
          onRegisterLocalClipBlob={registerLocalClipBlob}
          onCleanupDeletedClip={cleanupDeletedClip}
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
  voicePlayback: VoicePlaybackSnapshot;
  onTogglePlayVoiceClip: (clip: VoiceClipItem) => Promise<void>;
  onStopVoicePlayback: () => void;
  onRegisterLocalClipBlob: (clipId: string, blob: Blob) => void;
  onCleanupDeletedClip: (clip: VoiceClipItem) => void;
  onClose: () => void;
  onAutoSave: (note: NoteRow) => Promise<void>;
  onSave: (note: NoteRow) => Promise<void>;
  onDelete?: () => Promise<void>;
}

function NoteEditorModal({
  initialNote,
  isNew,
  voicePlayback,
  onTogglePlayVoiceClip,
  onStopVoicePlayback,
  onRegisterLocalClipBlob,
  onCleanupDeletedClip,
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
  const [voiceClips, setVoiceClips] = useState<VoiceClipItem[]>(() =>
    initialNote.note_type === 'voice' ? ((initialNote.items || []) as VoiceClipItem[]) : [],
  );
  const [isRecording, setIsRecording] = useState(false);
  const [recordingElapsedMs, setRecordingElapsedMs] = useState(0);
  const [voiceError, setVoiceError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const checklistInputRefs = useRef<Record<string, HTMLTextAreaElement | null>>({});
  const ledgerCellRefs = useRef<Record<string, HTMLTextAreaElement | null>>({});
  const [pendingFocusId, setPendingFocusId] = useState<string | null>(null);
  const [hasPersistedOnce, setHasPersistedOnce] = useState(!isNew);
  const skipAutoSaveRef = useRef(false);
  const isFirstRenderRef = useRef(true);
  const mountedRef = useRef(true);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const mediaStreamRef = useRef<MediaStream | null>(null);
  const recordChunksRef = useRef<Blob[]>([]);
  const recordTimerRef = useRef<number | null>(null);
  const recordStartedAtRef = useRef<number>(0);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      if (recordTimerRef.current !== null) {
        window.clearInterval(recordTimerRef.current);
        recordTimerRef.current = null;
      }
      if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
        try {
          mediaRecorderRef.current.stop();
        } catch {
          // Ignore
        }
      }
      mediaStreamRef.current?.getTracks().forEach((t) => t.stop());
      mediaStreamRef.current = null;
    };
  }, []);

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
          : initialNote.note_type === 'voice'
            ? voiceClips.map((clip) => ({
                ...clip,
                label: sanitizePastedText(clip.label, true),
              }))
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
    voiceClips,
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
      if (note.note_type === 'voice') {
        return (note.items as VoiceClipItem[]).length > 0;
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
  }, [
    title,
    body,
    isPinned,
    leftHeader,
    rightHeader,
    extraHeaders,
    checklistItems,
    specialRows,
    voiceClips,
  ]);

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

  async function startVoiceRecording() {
    setVoiceError(null);
    onStopVoicePlayback();
    if (typeof navigator === 'undefined' || !navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setVoiceError('Microphone recording not supported in this browser');
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const chosenMime = pickSupportedAudioMime();
      const recorder = chosenMime
        ? new MediaRecorder(stream, { mimeType: chosenMime })
        : new MediaRecorder(stream);

      mediaStreamRef.current = stream;
      mediaRecorderRef.current = recorder;
      recordChunksRef.current = [];
      recordStartedAtRef.current = Date.now();
      setRecordingElapsedMs(0);
      setIsRecording(true);

      recordTimerRef.current = window.setInterval(() => {
        setRecordingElapsedMs(Math.max(0, Date.now() - recordStartedAtRef.current));
      }, 120);

      recorder.ondataavailable = (ev) => {
        if (ev.data && ev.data.size > 0) {
          recordChunksRef.current.push(ev.data);
        }
      };

      recorder.onstop = () => {
        if (recordTimerRef.current !== null) {
          window.clearInterval(recordTimerRef.current);
          recordTimerRef.current = null;
        }
        stream.getTracks().forEach((t) => t.stop());
        if (mediaStreamRef.current === stream) {
          mediaStreamRef.current = null;
        }
        mediaRecorderRef.current = null;

        const elapsedMs = Math.max(300, Date.now() - recordStartedAtRef.current);
        const actualMime = recorder.mimeType || chosenMime || 'audio/webm';
        const blob = new Blob(recordChunksRef.current, { type: actualMime });
        recordChunksRef.current = [];

        if (mountedRef.current) {
          setIsRecording(false);
          setRecordingElapsedMs(0);
        }

        if (blob.size === 0) return;

        const clipId = makeId();
        const ext = extForAudioMime(actualMime);
        const storagePath = `${initialNote.user_id}/${initialNote.id}/${clipId}.${ext}`;
        onRegisterLocalClipBlob(clipId, blob);

        const createdClip: VoiceClipItem = {
          id: clipId,
          label: '',
          storage_path: '',
          mime_type: actualMime,
          duration_ms: elapsedMs,
        };

        if (mountedRef.current) {
          setVoiceClips((prev) => [...prev, createdClip]);
        }

        void (async () => {
          const { error } = await supabase.storage
            .from('voice-notes')
            .upload(storagePath, blob, { contentType: actualMime, upsert: true });
          if (error) {
            if (mountedRef.current) {
              setVoiceError(error.message);
            }
            return;
          }
          if (mountedRef.current) {
            setVoiceClips((prev) =>
              prev.map((c) => (c.id === clipId ? { ...c, storage_path: storagePath } : c)),
            );
          } else {
            const noteWithPath = buildUpdatedNote();
            const currentClips = (noteWithPath.items as VoiceClipItem[]).some((c) => c.id === clipId)
              ? (noteWithPath.items as VoiceClipItem[]).map((c) =>
                  c.id === clipId ? { ...c, storage_path: storagePath } : c,
                )
              : [...(noteWithPath.items as VoiceClipItem[]), { ...createdClip, storage_path: storagePath }];
            await onAutoSave({
              ...noteWithPath,
              items: currentClips,
              updated_at: new Date().toISOString(),
            });
          }
        })();
      };

      recorder.start(250);
    } catch {
      setIsRecording(false);
      setVoiceError('Microphone access denied or unavailable');
    }
  }

  function stopVoiceRecording() {
    if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
      try {
        mediaRecorderRef.current.stop();
      } catch {
        setIsRecording(false);
      }
    } else {
      setIsRecording(false);
    }
  }

  function handleDismiss() {
    if (isRecording) {
      stopVoiceRecording();
    }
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
          placeholder={initialNote.note_type === 'voice' ? 'Label' : 'Title'}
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
                <div className="editor-checklist-actions">
                  <button
                    type="button"
                    className="icon-btn"
                    onClick={() => {
                      const copyItem: ChecklistNoteItem = {
                        id: makeId(),
                        text: item.text,
                        done: false,
                      };
                      setChecklistItems((prev) => {
                        const next = [...prev];
                        next.splice(idx + 1, 0, copyItem);
                        return next;
                      });
                      setPendingFocusId(copyItem.id);
                    }}
                    aria-label="Copy item below"
                    title="Copy item below"
                  >
                    <CopyRowSvg />
                  </button>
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
              </div>
            ))}

            <button
              type="button"
              className="ledger-add-row-btn"
              onClick={() => {
                const created: ChecklistNoteItem = { id: makeId(), text: '', done: false };
                setChecklistItems((prev) => [...prev, created]);
                setPendingFocusId(created.id);
              }}
            >
              + Add
            </button>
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

        {initialNote.note_type === 'voice' && (
          <div className="editor-voice">
            {voiceClips.map((clip) => {
              const isCurrent = voicePlayback.playingClipId === clip.id;
              const isPlaying = isCurrent && voicePlayback.isPlaying;
              const isLoading = voicePlayback.loadingClipId === clip.id;
              const totalMs = isCurrent && voicePlayback.durationMs > 0
                ? voicePlayback.durationMs
                : clip.duration_ms;
              const pct = isCurrent && totalMs > 0
                ? Math.min(100, Math.max(0, (voicePlayback.positionMs / totalMs) * 100))
                : 0;
              return (
                <div key={clip.id} className={`voice-clip-card ${isCurrent ? 'active' : ''}`}>
                  <div className="voice-clip-row">
                    <button
                      type="button"
                      className={`voice-play-btn large ${isCurrent ? 'active' : ''}`}
                      onClick={() => void onTogglePlayVoiceClip(clip)}
                      aria-label={isPlaying ? 'Pause clip' : 'Play clip'}
                    >
                      {isLoading ? '…' : isPlaying ? <PauseIconSvg /> : <PlayIconSvg />}
                    </button>
                    <input
                      type="text"
                      className="voice-clip-label-input"
                      placeholder="Clip label..."
                      value={clip.label}
                      onChange={(e) => {
                        const val = e.target.value;
                        setVoiceClips((prev) =>
                          prev.map((c) => (c.id === clip.id ? { ...c, label: val } : c)),
                        );
                      }}
                      onPaste={(e) =>
                        applyCleanPaste(
                          e,
                          clip.label,
                          (next) =>
                            setVoiceClips((prev) =>
                              prev.map((c) => (c.id === clip.id ? { ...c, label: next } : c)),
                            ),
                          true,
                        )
                      }
                    />
                    <span className={`voice-duration ${isCurrent ? 'active' : ''}`}>
                      {isCurrent
                        ? `${formatVoiceDuration(voicePlayback.positionMs)} / ${formatVoiceDuration(totalMs)}`
                        : formatVoiceDuration(totalMs)}
                    </span>
                    <button
                      type="button"
                      className="icon-btn danger"
                      onClick={() => {
                        onCleanupDeletedClip(clip);
                        setVoiceClips((prev) => prev.filter((c) => c.id !== clip.id));
                      }}
                      aria-label="Remove clip"
                    >
                      ×
                    </button>
                  </div>
                  {isCurrent && (
                    <div className="voice-progress-track">
                      <div className="voice-progress-fill" style={{ width: `${pct}%` }} />
                    </div>
                  )}
                </div>
              );
            })}

            <button
              type="button"
              className={`voice-record-btn ${isRecording ? 'recording' : ''}`}
              onClick={() => {
                if (isRecording) {
                  stopVoiceRecording();
                } else {
                  void startVoiceRecording();
                }
              }}
            >
              <span className={`voice-record-dot ${isRecording ? 'recording' : ''}`} />
              <span>
                {isRecording ? `Stop (${formatVoiceDuration(recordingElapsedMs)})` : 'Record'}
              </span>
            </button>

            {(voiceError || voicePlayback.error) && (
              <p className="voice-error-text">{voiceError || voicePlayback.error}</p>
            )}
          </div>
        )}
        </div>
      </div>
    </div>
  );
}
