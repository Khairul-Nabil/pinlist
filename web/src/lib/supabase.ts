import { createClient } from '@supabase/supabase-js';

const supabaseUrl =
  import.meta.env.VITE_SUPABASE_URL || 'https://zwijwfzwyezkmlqvgvbd.supabase.co';
const supabaseAnonKey =
  import.meta.env.VITE_SUPABASE_ANON_KEY ||
  'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inp3aWp3Znp3eWV6a21scXZndmJkIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY3MzgxNDUsImV4cCI6MjExMjMxNDE0NX0.xDAAQO7JLvc882g-qSM3BwRrD-1w-JTxtHWDxgPr0t0';

export const supabase = createClient(supabaseUrl, supabaseAnonKey, {
  auth: {
    flowType: 'pkce',
    detectSessionInUrl: true,
    persistSession: true,
    autoRefreshToken: true,
  },
});
