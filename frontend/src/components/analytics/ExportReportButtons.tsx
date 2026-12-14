import { Download, FileSpreadsheet } from 'lucide-react';
import { useState } from 'react';
import { Button } from '../ui/Button';
import { useToast } from '../../context/ToastContext';
import { extractErrorMessage } from '../../lib/formatters';
import {
  downloadAnalyticsExport,
  type DateRangeParams,
  type ExportFormat,
  type ExportReportType,
} from '../../services/analyticsService';

interface ExportReportButtonsProps {
  reportType: ExportReportType;
  dateParams: DateRangeParams;
  labelPrefix?: string;
}

export function ExportReportButtons({
  reportType,
  dateParams,
  labelPrefix = '',
}: ExportReportButtonsProps) {
  const { showToast } = useToast();
  const [downloadingFormat, setDownloadingFormat] = useState<ExportFormat | null>(null);

  const handleExport = async (format: ExportFormat) => {
    setDownloadingFormat(format);
    try {
      await downloadAnalyticsExport(reportType, format, dateParams);
      showToast({
        tone: 'success',
        title: 'Report exported',
        description: `Downloaded ${reportType} report (${format.toUpperCase()}).`,
      });
    } catch (err) {
      showToast({
        tone: 'error',
        title: 'Export failed',
        description: extractErrorMessage(err, `Failed to export ${reportType} ${format.toUpperCase()} report.`),
      });
    } finally {
      setDownloadingFormat(null);
    }
  };

  return (
    <div className="inline-flex flex-wrap items-center gap-2">
      <Button
        variant="secondary"
        onClick={() => void handleExport('pdf')}
        disabled={downloadingFormat !== null}
      >
        <Download className="h-4 w-4" aria-hidden="true" />
        {downloadingFormat === 'pdf'
          ? 'Exporting PDF...'
          : `${labelPrefix ? labelPrefix + ' ' : ''}PDF`}
      </Button>
      <Button
        variant="secondary"
        onClick={() => void handleExport('xlsx')}
        disabled={downloadingFormat !== null}
      >
        <FileSpreadsheet className="h-4 w-4" aria-hidden="true" />
        {downloadingFormat === 'xlsx'
          ? 'Exporting XLSX...'
          : `${labelPrefix ? labelPrefix + ' ' : ''}Excel (.xlsx)`}
      </Button>
    </div>
  );
}
