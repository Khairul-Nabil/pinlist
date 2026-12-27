import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { Session } from '@supabase/supabase-js';
import { supabase } from './lib/supabase';
import type { NoteRow, TaskRow, VoiceClipItem } from './types';
import { NotesSection } from './components/NotesSection';

function PinIcon({ size = 20 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M16 12V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v8l-2.3 2.3c-.45.45-.13 1.2.5 1.2H11v5.5c0 .55.45 1 1 1s1-.45 1-1V15.5h4.8c.63 0 .95-.75.5-1.2L16 12z" />
    </svg>
  );
}

function GitHubIcon({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M12 2C6.477 2 2 6.484 2 12.017c0 4.425 2.865 8.18 6.839 9.504.5.092.682-.217.682-.483 0-.237-.008-.868-.013-1.703-2.782.605-3.369-1.343-3.369-1.343-.454-1.158-1.11-1.466-1.11-1.466-.908-.62.069-.608.069-.608 1.003.07 1.53 1.032 1.53 1.032.892 1.53 2.341 1.088 2.91.832.092-.647.35-1.088.636-1.338-2.22-.253-4.555-1.113-4.555-4.951 0-1.093.39-1.988 1.029-2.688-.103-.253-.446-1.272.098-2.65 0 0 .84-.27 2.75 1.026A9.564 9.564 0 0 1 12 6.844c.85.004 1.705.115 2.504.337 1.909-1.296 2.747-1.027 2.747-1.027.546 1.379.202 2.398.1 2.651.64.7 1.028 1.595 1.028 2.688 0 3.848-2.339 4.695-4.566 4.943.359.309.678.92 0.678 1.855 0 1.338-.012 2.419-.012 2.747 0 .268.18.58.688.482A10.019 10.019 0 0 0 22 12.017C22 6.484 17.522 2 12 2z" />
    </svg>
  );
}

function SyncIcon({ spinning }: { spinning: boolean }) {
  return (
    <svg
      className={spinning ? 'spin' : undefined}
      width="20"
      height="20"
      viewBox="0 0 24 24"
      fill="currentColor"
      aria-hidden="true"
    >
      <path d="M12 4V1L8 5l4 4V6c3.31 0 6 2.69 6 6 0 1.01-.25 1.97-.7 2.8l1.46 1.46C19.54 15.03 20 13.57 20 12c0-4.42-3.58-8-8-8zm0 14c-3.31 0-6-2.69-6-6 0-1.01.25-1.97.7-2.8L5.24 7.74C4.46 8.97 4 10.43 4 12c0 4.42 3.58 8 8 8v3l4-4-4-4v3z" />
    </svg>
  );
}

function CheckMarkSvg() {
  return (
    <svg className="check-svg" viewBox="0 0 24 24" aria-hidden="true">
      <path className="check-path" d="M4.5 12.5 9.5 17.5 19.5 6.5" />
    </svg>
  );
}

export function App() {
  const [session, setSession] = useState<Session | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [tasks, setTasks] = useState<TaskRow[]>([]);
  const [notes, setNotes] = useState<NoteRow[]>([]);
  const [activeTab, setActiveTab] = useState<'todo' | 'notes'>('todo');
  const [draft, setDraft] = useState('');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editingText, setEditingText] = useState('');
  const [liveStatus, setLiveStatus] = useState<'connecting' | 'live' | 'offline'>('connecting');
  const [isSyncing, setIsSyncing] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [completedExpanded, setCompletedExpanded] = useState(false);
  const [completingIds, setCompletingIds] = useState<Record<string, boolean>>({});
  const [draggingId, setDraggingId] = useState<string | null>(null);
  const [elevatedId, setElevatedId] = useState<string | null>(null);
  const [dragOffsetY, setDragOffsetY] = useState(0);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const menuRef = useRef<HTMLDivElement>(null);
  const rowRefs = useRef<Record<string, HTMLDivElement | null>>({});
  const prevTopsRef = useRef<Record<string, number>>({});
  const holdTimerRef = useRef<number | null>(null);
  const dragStateRef = useRef<{
    active: boolean;
    id: string;
    startY: number;
    pointerId: number;
  } | null>(null);
  const suppressNextEditClickRef = useRef(false);
  const noteDragActiveRef = useRef(false);

  const fetchTasks = useCallback(async () => {
    setIsSyncing(true);
    const { data, error } = await supabase
      .from('tasks')
      .select('id,user_id,title,is_completed,sort_order,created_at,updated_at')
      .order('is_completed', { ascending: true })
      .order('sort_order', { ascending: true })
      .order('created_at', { ascending: false });

    setIsSyncing(false);
    if (error) {
      setErrorMsg(error.message);
      return;
    }
    setErrorMsg(null);
    if (!dragStateRef.current?.active) {
      setTasks((data as TaskRow[]) || []);
    }
  }, []);

  const fetchNotes = useCallback(async () => {
    const { data, error } = await supabase
      .from('notes')
      .select('id,user_id,note_type,title,body,items,left_header,right_header,group_name,is_pinned,sort_order,created_at,updated_at')
      .order('is_pinned', { ascending: false })
      .order('sort_order', { ascending: true })
      .order('updated_at', { ascending: false });

    if (error) {
      setErrorMsg(error.message);
      return;
    }
    if (!noteDragActiveRef.current) {
      setNotes((data as NoteRow[]) || []);
    }
  }, []);

  useEffect(() => {
    supabase.auth.getSession().then(({ data }) => {
      setSession(data.session);
      setAuthLoading(false);
    });

    const { data: listener } = supabase.auth.onAuthStateChange((_event, nextSession) => {
      setSession(nextSession);
      setAuthLoading(false);
    });

    return () => {
      listener.subscription.unsubscribe();
    };
  }, []);

  useEffect(() => {
    if (!menuOpen) return;
    function handleOutsideClick(e: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, [menuOpen]);

  useEffect(() => {
    if (!session) {
      setTasks([]);
      setNotes([]);
      return;
    }

    fetchTasks();
    fetchNotes();

    const channel = supabase
      .channel('pinlist-tasks-web')
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'tasks' },
        () => {
          if (!dragStateRef.current?.active) {
            fetchTasks();
          }
        },
      )
      .subscribe((status) => {
        if (status === 'SUBSCRIBED') setLiveStatus('live');
        else if (status === 'CLOSED' || status === 'CHANNEL_ERROR') setLiveStatus('offline');
        else setLiveStatus('connecting');
      });

    const notesChannel = supabase
      .channel('pinlist-notes-web')
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'notes' },
        () => {
          if (!noteDragActiveRef.current) {
            fetchNotes();
          }
        },
      )
      .subscribe();

    return () => {
      supabase.removeChannel(channel);
      supabase.removeChannel(notesChannel);
    };
  }, [session, fetchTasks, fetchNotes]);

  async function handleSaveNote(note: NoteRow) {
    if (!session) return;
    const payload: NoteRow = {
      ...note,
      group_name: (note.group_name ?? '').trim(),
      user_id: session.user.id,
      updated_at: new Date().toISOString(),
    };
    setNotes((prev) => {
      const exists = prev.some((n) => n.id === payload.id);
      const next = exists ? prev.map((n) => (n.id === payload.id ? payload : n)) : [payload, ...prev];
      return [...next].sort((a, b) => {
        if (a.is_pinned !== b.is_pinned) return a.is_pinned ? -1 : 1;
        if (a.sort_order !== b.sort_order) return a.sort_order - b.sort_order;
        return new Date(b.updated_at).getTime() - new Date(a.updated_at).getTime();
      });
    });

    const { error } = await supabase.from('notes').upsert(payload);
    if (error) {
      setErrorMsg(error.message);
      void fetchNotes();
    }
  }

  async function handleToggleNotePinned(note: NoteRow) {
    const targetPinned = !note.is_pinned;
    const targetGroup = targetPinned ? '' : (note.group_name ?? '').trim();
    const minGroupOrder = notes
      .filter((n) => {
        if (n.is_pinned !== targetPinned) return false;
        return targetPinned ? true : (n.group_name ?? '').trim() === targetGroup;
      })
      .reduce((min, n) => Math.min(min, n.sort_order), 0);
    await handleSaveNote({
      ...note,
      is_pinned: targetPinned,
      sort_order: minGroupOrder - 1,
    });
  }

  async function handleSetNoteGroup(note: NoteRow, groupName: string) {
    const cleanGroup = groupName.trim();
    const minBucketOrder = notes
      .filter((n) => !n.is_pinned && (n.group_name ?? '').trim() === cleanGroup)
      .reduce((min, n) => Math.min(min, n.sort_order), 0);
    await handleSaveNote({
      ...note,
      group_name: cleanGroup,
      sort_order: note.is_pinned ? note.sort_order : minBucketOrder - 1,
    });
  }

  async function handleRenameNoteGroup(oldName: string, newName: string) {
    if (!session) return;
    const cleanOld = oldName.trim();
    const cleanNew = newName.trim();
    if (!cleanOld || !cleanNew || cleanOld === cleanNew) return;
    const now = new Date().toISOString();
    const matching = notes.filter((n) => (n.group_name ?? '').trim() === cleanOld);
    if (matching.length === 0) return;

    const updatedRows = matching.map((n) => ({
      ...n,
      group_name: cleanNew,
      updated_at: now,
    }));
    const byId = new Map(updatedRows.map((n) => [n.id, n]));
    setNotes((prev) => prev.map((n) => byId.get(n.id) ?? n));

    const { error } = await supabase.from('notes').upsert(updatedRows, { onConflict: 'id' });
    if (error) {
      setErrorMsg(error.message);
      void fetchNotes();
    }
  }

  async function handleClearNoteGroup(groupName: string) {
    if (!session) return;
    const cleanGroup = groupName.trim();
    if (!cleanGroup) return;
    const now = new Date().toISOString();
    const matching = notes.filter((n) => (n.group_name ?? '').trim() === cleanGroup);
    if (matching.length === 0) return;

    const minUngroupedOrder = notes
      .filter((n) => !n.is_pinned && !(n.group_name ?? '').trim())
      .reduce((min, n) => Math.min(min, n.sort_order), 0);

    const updatedRows = matching.map((n, idx) => ({
      ...n,
      group_name: '',
      sort_order: n.is_pinned ? n.sort_order : minUngroupedOrder - matching.length + idx,
      updated_at: now,
    }));
    const byId = new Map(updatedRows.map((n) => [n.id, n]));
    setNotes((prev) => prev.map((n) => byId.get(n.id) ?? n));

    const { error } = await supabase.from('notes').upsert(updatedRows, { onConflict: 'id' });
    if (error) {
      setErrorMsg(error.message);
      void fetchNotes();
    }
  }

  function applyNoteBucketOrder(allNotes: NoteRow[], reorderedGroup: NoteRow[]): NoteRow[] {
    if (reorderedGroup.length === 0) return allNotes;
    const bucketIds = new Set(reorderedGroup.map((n) => n.id));
    let cursor = 0;
    return allNotes.map((n) => (bucketIds.has(n.id) ? reorderedGroup[cursor++] ?? n : n));
  }

  async function handleReorderNotes(reorderedGroup: NoteRow[]) {
    if (!session || reorderedGroup.length === 0) return;
    const now = new Date().toISOString();
    const updatedGroup = reorderedGroup.map((n, i) => ({
      ...n,
      sort_order: i,
      updated_at: now,
    }));

    setNotes((prev) => applyNoteBucketOrder(prev, updatedGroup));

    const { error } = await supabase.from('notes').upsert(updatedGroup, { onConflict: 'id' });
    if (error) {
      setErrorMsg(error.message);
      void fetchNotes();
    }
  }

  async function handleDeleteNote(noteId: string) {
    const target = notes.find((n) => n.id === noteId);
    setNotes((prev) => prev.filter((n) => n.id !== noteId));
    if (target?.note_type === 'voice' && Array.isArray(target.items)) {
      const storagePaths = (target.items as VoiceClipItem[])
        .map((c) => c.storage_path)
        .filter((p): p is string => Boolean(p));
      if (storagePaths.length > 0) {
        void supabase.storage.from('voice-notes').remove(storagePaths);
      }
    }
    const { error } = await supabase.from('notes').delete().eq('id', noteId);
    if (error) {
      setErrorMsg(error.message);
      void fetchNotes();
    }
  }

  const activeTasks = useMemo(() => tasks.filter((t) => !t.is_completed), [tasks]);
  const completedTasks = useMemo(
    () =>
      tasks
        .filter((t) => t.is_completed)
        .sort(
          (a, b) =>
            new Date(b.updated_at).getTime() - new Date(a.updated_at).getTime() ||
            new Date(b.created_at).getTime() - new Date(a.created_at).getTime(),
        ),
    [tasks],
  );
  const activeTasksRef = useRef<TaskRow[]>(activeTasks);
  activeTasksRef.current = activeTasks;
  const completedTasksRef = useRef<TaskRow[]>(completedTasks);
  completedTasksRef.current = completedTasks;

  const activeOrderSignature = useMemo(() => activeTasks.map((t) => t.id).join(','), [activeTasks]);

  useLayoutEffect(() => {
    const newTops: Record<string, number> = {};
    for (const task of activeTasks) {
      const el = rowRefs.current[task.id];
      if (!el) continue;
      const newTop = el.getBoundingClientRect().top;
      newTops[task.id] = newTop;

      if (draggingId === task.id) continue;
      const prevTop = prevTopsRef.current[task.id];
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
  }, [activeOrderSignature, activeTasks, draggingId]);

  const githubUsername =
    (session?.user.user_metadata?.user_name as string | undefined) ||
    (session?.user.user_metadata?.preferred_username as string | undefined) ||
    session?.user.email ||
    'GitHub';

  async function handleSignInWithGitHub() {
    setErrorMsg(null);
    const { error } = await supabase.auth.signInWithOAuth({
      provider: 'github',
      options: { redirectTo: window.location.origin },
    });
    if (error) setErrorMsg(error.message);
  }

  async function handleSignOut() {
    setMenuOpen(false);
    await supabase.auth.signOut();
  }

  async function handleAddTask(e: React.FormEvent) {
    e.preventDefault();
    const title = draft.trim();
    if (!title || !session) return;

    const minOrder = activeTasks.reduce((min, t) => Math.min(min, t.sort_order), 0);
    const now = new Date().toISOString();
    const newRow: TaskRow = {
      id: crypto.randomUUID(),
      user_id: session.user.id,
      title,
      is_completed: false,
      sort_order: minOrder - 1,
      created_at: now,
      updated_at: now,
    };

    setDraft('');
    setTasks((prev) => [newRow, ...prev]);

    const { error } = await supabase.from('tasks').insert(newRow);
    if (error) {
      setErrorMsg(error.message);
      fetchTasks();
    }
  }

  async function commitToggle(task: TaskRow) {
    const nextCompleted = !task.is_completed;
    const now = new Date().toISOString();
    setTasks((prev) =>
      prev.map((t) =>
        t.id === task.id ? { ...t, is_completed: nextCompleted, updated_at: now } : t,
      ),
    );

    const { error } = await supabase
      .from('tasks')
      .update({ is_completed: nextCompleted, updated_at: now })
      .eq('id', task.id);
    if (error) {
      setErrorMsg(error.message);
      fetchTasks();
    }
  }

  function handleToggle(task: TaskRow) {
    if (task.is_completed) {
      commitToggle(task);
      return;
    }
    if (completingIds[task.id]) return;

    setCompletingIds((prev) => ({ ...prev, [task.id]: true }));
    window.setTimeout(() => {
      setCompletingIds((prev) => {
        const next = { ...prev };
        delete next[task.id];
        return next;
      });
      commitToggle(task);
    }, 280);
  }

  function startEdit(task: TaskRow) {
    if (suppressNextEditClickRef.current) {
      suppressNextEditClickRef.current = false;
      return;
    }
    setEditingId(task.id);
    setEditingText(task.title);
  }

  async function saveEdit(task: TaskRow) {
    const trimmed = editingText.trim();
    setEditingId(null);
    if (!trimmed || trimmed === task.title) return;

    const now = new Date().toISOString();
    setTasks((prev) =>
      prev.map((t) => (t.id === task.id ? { ...t, title: trimmed, updated_at: now } : t)),
    );

    const { error } = await supabase
      .from('tasks')
      .update({ title: trimmed, updated_at: now })
      .eq('id', task.id);
    if (error) {
      setErrorMsg(error.message);
      fetchTasks();
    }
  }

  async function persistActiveOrder(reorderedActive: TaskRow[]) {
    const now = new Date().toISOString();
    const updatedActive = reorderedActive.map((t, i) => ({
      ...t,
      sort_order: i,
      updated_at: now,
    }));

    setTasks([...updatedActive, ...completedTasksRef.current]);

    const { error } = await supabase.from('tasks').upsert(updatedActive, { onConflict: 'id' });
    if (error) {
      setErrorMsg(error.message);
      fetchTasks();
    }
  }

  async function moveActiveTask(index: number, delta: number) {
    const target = index + delta;
    if (target < 0 || target >= activeTasks.length) return;

    const movedTask = activeTasks[index];
    setElevatedId(movedTask.id);
    window.setTimeout(() => {
      setElevatedId((curr) => (curr === movedTask.id ? null : curr));
    }, 320);

    const reordered = [...activeTasks];
    const [moved] = reordered.splice(index, 1);
    reordered.splice(target, 0, moved);
    await persistActiveOrder(reordered);
  }

  async function handleDelete(taskId: string) {
    setTasks((prev) => prev.filter((t) => t.id !== taskId));
    const { error } = await supabase.from('tasks').delete().eq('id', taskId);
    if (error) {
      setErrorMsg(error.message);
      fetchTasks();
    }
  }

  function cancelHoldTimer() {
    if (holdTimerRef.current !== null) {
      window.clearTimeout(holdTimerRef.current);
      holdTimerRef.current = null;
    }
  }

  function handleCardPointerDown(e: React.PointerEvent<HTMLDivElement>, task: TaskRow) {
    if (editingId === task.id) return;
    if ((e.target as HTMLElement).closest('button, input')) return;
    if (e.button !== 0) return;

    const cardEl = e.currentTarget;
    const pointerId = e.pointerId;
    const startY = e.clientY;
    cancelHoldTimer();

    dragStateRef.current = {
      active: false,
      id: task.id,
      startY,
      pointerId,
    };

    holdTimerRef.current = window.setTimeout(() => {
      const current = dragStateRef.current;
      if (!current || current.id !== task.id) return;
      current.active = true;
      suppressNextEditClickRef.current = true;
      try {
        cardEl.setPointerCapture(pointerId);
      } catch {
        // Ignore if pointer already released
      }
      setDraggingId(task.id);
      setDragOffsetY(0);
    }, 160);
  }

  function handleCardPointerMove(e: React.PointerEvent<HTMLDivElement>, task: TaskRow) {
    const state = dragStateRef.current;
    if (!state || state.id !== task.id) return;

    if (!state.active) {
      if (Math.abs(e.clientY - state.startY) > 10) {
        cancelHoldTimer();
        dragStateRef.current = null;
      }
      return;
    }

    e.preventDefault();
    const offset = e.clientY - state.startY;
    setDragOffsetY(offset);

    const draggedEl = rowRefs.current[task.id];
    if (!draggedEl) return;
    const draggedRect = draggedEl.getBoundingClientRect();
    const draggedCenterY = draggedRect.top + draggedRect.height / 2;

    const currentActive = activeTasksRef.current;
    const fromIdx = currentActive.findIndex((t) => t.id === task.id);
    if (fromIdx === -1) return;

    for (let i = 0; i < currentActive.length; i++) {
      if (i === fromIdx) continue;
      const candidate = currentActive[i];
      const el = rowRefs.current[candidate.id];
      if (!el) continue;
      const rect = el.getBoundingClientRect();
      const crossedDown = i > fromIdx && draggedCenterY > rect.top + rect.height * 0.5;
      const crossedUp = i < fromIdx && draggedCenterY < rect.bottom - rect.height * 0.5;
      if (crossedDown || crossedUp) {
        const reordered = [...currentActive];
        const [moved] = reordered.splice(fromIdx, 1);
        reordered.splice(i, 0, moved);
        setTasks([...reordered, ...completedTasksRef.current]);

        const shift = rect.top - draggedRect.top;
        state.startY += shift;
        setDragOffsetY(e.clientY - state.startY);
        break;
      }
    }
  }

  function finishDrag(e: React.PointerEvent<HTMLDivElement>) {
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
    persistActiveOrder(activeTasksRef.current);
  }

  if (authLoading) {
    return (
      <main className="app-shell">
        <div className="auth-card">
          <div className="brand-icon" style={{ margin: '0 auto' }}>
            <PinIcon />
          </div>
          <p className="auth-desc" style={{ marginTop: 16, marginBottom: 0 }}>
            Loading PinList…
          </p>
        </div>
      </main>
    );
  }

  if (!session) {
    return (
      <main className="app-shell">
        <div className="auth-card">
          <div className="brand-icon" style={{ margin: '0 auto', width: 52, height: 52 }}>
            <PinIcon size={26} />
          </div>
          <h1 className="auth-title">PinList</h1>
          <p className="auth-desc">
            Keep a live checklist pinned in your Android notification shade and synced in real time
            across your PC.
          </p>
          {errorMsg && <div className="error-banner">{errorMsg}</div>}
          <button type="button" className="btn-github" onClick={handleSignInWithGitHub}>
            <GitHubIcon />
            Sign in with GitHub
          </button>
        </div>
      </main>
    );
  }

  const syncClass = isSyncing ? 'syncing' : liveStatus === 'live' ? 'live' : '';

  return (
    <main className="app-shell">
      <header className="header">
        <div className="brand">
          <div className="brand-icon">
            <PinIcon />
          </div>
          <h1 className="brand-title">PinList</h1>
        </div>

        <div className="header-actions" ref={menuRef}>
          <button
            type="button"
            className={`header-icon-btn ${syncClass}`}
            onClick={() => {
              void fetchTasks();
              void fetchNotes();
            }}
            aria-label="Sync now"
            title="Sync now"
          >
            <SyncIcon spinning={isSyncing} />
          </button>

          <button
            type="button"
            className="header-icon-btn"
            onClick={() => setMenuOpen((prev) => !prev)}
            aria-label="Menu"
            aria-expanded={menuOpen}
          >
            <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
              <path d="M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z" />
            </svg>
          </button>

          {menuOpen && (
            <div className="menu-dropdown" role="menu">
              <div className="menu-account-row">
                <GitHubIcon size={20} />
                <div className="menu-account-meta">
                  <div className="menu-username">@{githubUsername}</div>
                </div>
                <button type="button" className="btn-signout" onClick={handleSignOut}>
                  Sign out
                </button>
              </div>
            </div>
          )}
        </div>
      </header>

      <div className="tab-switcher" role="tablist" aria-label="PinList Sections">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'todo'}
          className={`tab-btn ${activeTab === 'todo' ? 'active' : ''}`}
          onClick={() => setActiveTab('todo')}
        >
          To-Do{activeTasks.length > 0 ? ` (${activeTasks.length})` : ''}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'notes'}
          className={`tab-btn ${activeTab === 'notes' ? 'active' : ''}`}
          onClick={() => setActiveTab('notes')}
        >
          Notes{notes.length > 0 ? ` (${notes.length})` : ''}
        </button>
      </div>

      {errorMsg && <div className="error-banner">{errorMsg}</div>}

      {activeTab === 'notes' ? (
        <NotesSection
          notes={notes}
          userId={session.user.id}
          onSaveNote={handleSaveNote}
          onTogglePinned={handleToggleNotePinned}
          onSetNoteGroup={handleSetNoteGroup}
          onRenameNoteGroup={handleRenameNoteGroup}
          onClearNoteGroup={handleClearNoteGroup}
          onReorderNotes={handleReorderNotes}
          onPreviewNotesOrder={(reorderedGroup) => {
            setNotes((prev) => applyNoteBucketOrder(prev, reorderedGroup));
          }}
          onDragActiveChange={(active) => {
            noteDragActiveRef.current = active;
          }}
          onDeleteNote={handleDeleteNote}
        />
      ) : (
        <>
      <form className="composer" onSubmit={handleAddTask}>
        <input
          className="composer-input"
          type="text"
          value={draft}
          onChange={(e) => setDraft(e.target.value)}
          onPaste={(e) => {
            const raw = e.clipboardData.getData('text/plain');
            if (!raw) return;
            e.preventDefault();
            const clean = raw
              .replace(/[\u200B-\u200F\u202A-\u202E\u2060\uFEFF]/g, '')
              .replace(/[\u00A0\u2007\u202F]/g, ' ')
              .replace(/\s*[\r\n]+\s*/g, ' ')
              .trim();
            const el = e.currentTarget;
            const start = el.selectionStart ?? draft.length;
            const end = el.selectionEnd ?? draft.length;
            setDraft(draft.slice(0, start) + clean + draft.slice(end));
          }}
          placeholder="Add new To-Do"
        />
        <button type="submit" className="btn-add" disabled={!draft.trim()} aria-label="Add task">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor">
            <path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z" />
          </svg>
        </button>
      </form>

      {activeTasks.length === 0 && completedTasks.length === 0 ? (
        <div className="empty-card">
          <div style={{ color: 'var(--primary)', opacity: 0.75 }}>
            <PinIcon size={32} />
          </div>
          <h2 style={{ margin: '10px 0 4px', fontSize: 16 }}>No pinned tasks yet</h2>
          <p style={{ margin: 0, fontSize: 13, color: 'var(--text-secondary)' }}>
            Add a task above to sync it immediately to your phone&apos;s notification shade.
          </p>
        </div>
      ) : null}

      {activeTasks.length > 0 && (
        <>
          <div className="section-header">
            <span>Active ({activeTasks.length})</span>
          </div>
          <div className="task-list">
            {activeTasks.map((task, idx) => {
              const isDragging = draggingId === task.id;
              const isElevated = !isDragging && elevatedId === task.id;
              const isVisuallyChecked = task.is_completed || Boolean(completingIds[task.id]);
              return (
                <div
                  key={task.id}
                  ref={(el) => {
                    rowRefs.current[task.id] = el;
                  }}
                  className={`task-card ${isDragging ? 'dragging' : isElevated ? 'elevated' : ''}`}
                  style={
                    isDragging
                      ? { transform: `translateY(${dragOffsetY}px) scale(1.02)` }
                      : undefined
                  }
                  onPointerDown={(e) => handleCardPointerDown(e, task)}
                  onPointerMove={(e) => handleCardPointerMove(e, task)}
                  onPointerUp={finishDrag}
                  onPointerCancel={finishDrag}
                >
                  <button
                    type="button"
                    className={`checkbox-btn ${isVisuallyChecked ? 'checked' : ''}`}
                    onClick={() => handleToggle(task)}
                    aria-label={`Complete ${task.title}`}
                  >
                    {isVisuallyChecked && <CheckMarkSvg />}
                  </button>
                  <div className="task-body" onClick={() => startEdit(task)}>
                    {editingId === task.id ? (
                      <input
                        className="edit-input"
                        autoFocus
                        value={editingText}
                        onClick={(e) => e.stopPropagation()}
                        onChange={(e) => setEditingText(e.target.value)}
                        onBlur={() => saveEdit(task)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') saveEdit(task);
                          if (e.key === 'Escape') setEditingId(null);
                        }}
                      />
                    ) : (
                      <p className={`task-title ${isVisuallyChecked ? 'completed' : ''}`}>
                        {task.title}
                      </p>
                    )}
                  </div>

                  <div className="row-actions">
                    <button
                      type="button"
                      className="icon-btn"
                      disabled={idx === 0}
                      onClick={() => moveActiveTask(idx, -1)}
                      aria-label="Move up"
                    >
                      <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
                        <path d="M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z" />
                      </svg>
                    </button>
                    <button
                      type="button"
                      className="icon-btn"
                      disabled={idx === activeTasks.length - 1}
                      onClick={() => moveActiveTask(idx, 1)}
                      aria-label="Move down"
                    >
                      <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor">
                        <path d="M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z" />
                      </svg>
                    </button>
                    <button
                      type="button"
                      className="icon-btn danger"
                      onClick={() => handleDelete(task.id)}
                      aria-label="Delete task"
                    >
                      <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
                        <path d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z" />
                      </svg>
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </>
      )}

      {completedTasks.length > 0 && (
        <>
          <div className="section-header" style={{ marginTop: 22 }}>
            <button
              type="button"
              className="completed-toggle"
              onClick={() => setCompletedExpanded((prev) => !prev)}
              aria-expanded={completedExpanded}
            >
              <span>Completed ({completedTasks.length})</span>
              <svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                {completedExpanded ? (
                  <path d="M7.41 15.41 12 10.83l4.59 4.58L18 14l-6-6-6 6z" />
                ) : (
                  <path d="M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6z" />
                )}
              </svg>
            </button>
          </div>
          {completedExpanded && (
            <div className="task-list">
              {completedTasks.map((task) => (
                <div key={task.id} className="task-card">
                  <button
                    type="button"
                    className="checkbox-btn checked"
                    onClick={() => handleToggle(task)}
                    aria-label={`Uncheck ${task.title}`}
                  >
                    <CheckMarkSvg />
                  </button>
                  <div className="task-body" onClick={() => startEdit(task)}>
                    {editingId === task.id ? (
                      <input
                        className="edit-input"
                        autoFocus
                        value={editingText}
                        onClick={(e) => e.stopPropagation()}
                        onChange={(e) => setEditingText(e.target.value)}
                        onBlur={() => saveEdit(task)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') saveEdit(task);
                          if (e.key === 'Escape') setEditingId(null);
                        }}
                      />
                    ) : (
                      <p className="task-title completed">{task.title}</p>
                    )}
                  </div>
                  <button
                    type="button"
                    className="icon-btn danger"
                    onClick={() => handleDelete(task.id)}
                    aria-label="Delete task"
                  >
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
                      <path d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z" />
                    </svg>
                  </button>
                </div>
              ))}
            </div>
          )}
        </>
      )}
        </>
      )}
    </main>
  );
}
