export interface TaskRow {
  id: string;
  user_id: string;
  title: string;
  is_completed: boolean;
  sort_order: number;
  created_at: string;
  updated_at: string;
}

export type NoteType = 'checklist' | 'normal' | 'special';

export interface ChecklistNoteItem {
  id: string;
  text: string;
  done: boolean;
}

export interface SpecialNoteRow {
  id: string;
  left: string;
  right: string;
  extras?: string[];
  done: boolean;
}

export interface NoteRow {
  id: string;
  user_id: string;
  note_type: NoteType;
  title: string;
  body: string;
  items: ChecklistNoteItem[] | SpecialNoteRow[];
  left_header: string;
  right_header: string;
  group_name?: string;
  is_pinned: boolean;
  sort_order: number;
  created_at: string;
  updated_at: string;
}
