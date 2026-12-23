import { useCallback, useEffect, useState } from 'react';
import { toApiError } from '../api/client';
import { fetchAuditLogs } from '../api/services';
import type { AuditLogEntry, PageResponse } from '../api/types';
import { EmptyState, ErrorBanner, Loading, Pagination, SectionCard } from '../components/ui';
import { formatDateTime, titleCase } from '../utils/format';

const PAGE_SIZE = 15;

export default function AuditLogsPage() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<AuditLogEntry> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async (pageIndex: number) => {
    setLoading(true);
    setError('');
    try {
      setData(await fetchAuditLogs(pageIndex, PAGE_SIZE));
    } catch (err) {
      setError(toApiError(err).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(page);
  }, [page, load]);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>Audit logs</h1>
          <p className="muted">Who did what and when. Every key write action is recorded in the same transaction.</p>
        </div>
      </div>

      <SectionCard className="table-card">
        {loading && <Loading label="Loading audit logs..." />}
        {!loading && error && <ErrorBanner message={error} onRetry={() => load(page)} />}
        {!loading && !error && data && data.content.length === 0 && (
          <EmptyState title="No audit entries yet" hint="Issue a policy or record a payment to create the first entry." />
        )}
        {!loading && !error && data && data.content.length > 0 && (
          <>
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>When</th>
                    <th>Actor</th>
                    <th>Action</th>
                    <th>Entity</th>
                    <th>Details</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((entry) => (
                    <tr key={entry.id}>
                      <td className="nowrap">{formatDateTime(entry.createdAt)}</td>
                      <td>
                        {entry.actorName || entry.actorEmail || 'System'}
                        {entry.actorName && entry.actorEmail && <div className="cell-sub">{entry.actorEmail}</div>}
                      </td>
                      <td>
                        <span className="action-tag">{titleCase(entry.action)}</span>
                      </td>
                      <td>
                        {titleCase(entry.entityType)}
                        {entry.entityId !== undefined && entry.entityId !== null ? ` #${entry.entityId}` : ''}
                      </td>
                      <td>{entry.details || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onChange={setPage} />
          </>
        )}
      </SectionCard>
    </div>
  );
}
