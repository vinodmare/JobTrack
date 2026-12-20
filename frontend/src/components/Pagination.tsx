interface Props {
  page: number; // 0-based
  totalPages: number;
  onChange: (page: number) => void;
}

export function Pagination({ page, totalPages, onChange }: Props) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pagination" aria-label="Pagination">
      <button type="button" className="btn" onClick={() => onChange(page - 1)} disabled={page <= 0}>
        Previous
      </button>
      <span aria-live="polite">
        Page {page + 1} of {totalPages}
      </span>
      <button type="button" className="btn" onClick={() => onChange(page + 1)} disabled={page >= totalPages - 1}>
        Next
      </button>
    </nav>
  );
}
