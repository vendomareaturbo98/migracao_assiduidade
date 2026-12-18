import { useEffect, useMemo, useState } from "react";
import "./Pagination.css";

export function usePagination(items, resetKey = "") {
  const [page, setPage] = useState(1);
  const pageCount = Math.max(1, Math.ceil(items.length / 20));

  useEffect(() => {
    setPage(1);
  }, [resetKey]);

  useEffect(() => {
    setPage(current => Math.min(current, pageCount));
  }, [pageCount]);

  const pageItems = useMemo(
    () => items.slice((page - 1) * 20, page * 20),
    [items, page],
  );

  return { page, setPage, pageCount, items: pageItems };
}

export function Pagination({ page, total, pageCount, onPageChange }) {
  if (total <= 20) return null;
  const inicio = (page - 1) * 20 + 1;
  const fim = Math.min(page * 20, total);

  return (
    <nav className="list-pagination" aria-label="Paginação da lista">
      <span>Exibindo {inicio}–{fim} de {total}</span>
      <div className="list-pagination-actions">
        <button type="button" onClick={() => onPageChange(1)} disabled={page === 1} aria-label="Primeira página">«</button>
        <button type="button" onClick={() => onPageChange(page - 1)} disabled={page === 1}>Anterior</button>
        <span>Página {page} de {pageCount}</span>
        <button type="button" onClick={() => onPageChange(page + 1)} disabled={page === pageCount}>Próxima</button>
        <button type="button" onClick={() => onPageChange(pageCount)} disabled={page === pageCount} aria-label="Última página">»</button>
      </div>
    </nav>
  );
}
