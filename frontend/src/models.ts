export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export type Status = 'OPEN' | 'IN_PROGRESS' | 'WAITING_FOR_USER' | 'RESOLVED' | 'CLOSED';

export interface Ticket {
  id: number;
  title: string;
  description: string;
  priority: Priority;
  status: Status;
  requester: string;
  assignee: string | null;
  createdAt: string;
  slaDueAt: string;
}

export interface Comment {
  id: number;
  parentCommentId: number | null;
  author: string;
  message: string;
  createdAt: string;
}

export interface Catalog {
  id: number;
  code: string;
  name: string;
  description: string;
  category: string;
  basePrice: number;
}

export interface Article {
  id: number;
  title: string;
  summary: string;
  content: string;
}

export interface Bootstrap {
  needsEmail: boolean;
  name: string;
  agents: { id: number; name: string }[];
  charges: Charge[];
  role: string;
  csrfToken: string;
  tickets: Ticket[];
  catalog: Catalog[];
  articles: Article[];
}

export interface HistoryEntry {
  id: number;
  type: string;
  actor: string;
  occurredAt: string;
}

export interface Incident {
  customerCount: number;
  similarity: number;
  threshold: number;
  revision: string;
  reports: Ticket[];
  runbook: Article;
  brief: { hypothesis: string; nextCheck: string; sources: string[]; mode: string };
  decision: string;
  finding: string;
  cache: string;
}

export interface InvestigationBoard {
  incidents: Incident[];
  separate: Ticket[];
  retrieval: string;
}

export interface Charge {
  ticketId: number;
  reason: string;
  amount: number;
  reference: string | null;
  method: string | null;
  paidAt: string | null;
  hasProof: boolean;
}
