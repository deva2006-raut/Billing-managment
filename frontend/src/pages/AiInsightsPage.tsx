import { AlertTriangle, Info, RefreshCw, ShieldAlert, Sparkles } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { TrendLineChart } from '../components/charts/TrendLineChart';
import { Badge } from '../components/ui/Badge';
import { Button } from '../components/ui/Button';
import { Card, CardBody, CardHeader } from '../components/ui/Card';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';
import { useAuth } from '../context/AuthContext';
import { extractErrorMessage, formatCurrency } from '../lib/formatters';
import {
  fetchAiForecast,
  fetchAiInsights,
  type AiForecastDto,
  type AiInsightsDto,
} from '../services/analyticsService';

const RISK_BADGE: Record<string, 'danger' | 'warning' | 'success' | 'neutral'> = {
  OUT_OF_STOCK: 'danger',
  HIGH: 'danger',
  MEDIUM: 'warning',
  LOW: 'success',
  INSUFFICIENT_DATA: 'neutral',
};

export function AiInsightsPage() {
  const { user, isInitializing } = useAuth();
  const isAuthorized = user?.activeRole === 'OWNER' || user?.activeRole === 'ADMIN';
  const activeBusiness = user?.memberships.find((m) => m.businessId === user.activeBusinessId);
  const fallbackCurrency = activeBusiness?.currencyCode ?? 'USD';

  const [horizonDays, setHorizonDays] = useState(14);
  const [lookbackDays, setLookbackDays] = useState(60);

  const [forecast, setForecast] = useState<AiForecastDto | null>(null);
  const [insights, setInsights] = useState<AiInsightsDto | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadAiData = useCallback(async () => {
    if (isInitializing || !user) {
      return;
    }
    if (!isAuthorized) {
      setIsLoading(false);
      return;
    }
    setIsLoading(true);
    setError(null);
    try {
      const [fRes, iRes] = await Promise.all([
        fetchAiForecast({ horizonDays, lookbackDays }),
        fetchAiInsights({ lookbackDays }),
      ]);
      setForecast(fRes);
      setInsights(iRes);
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to load AI intelligence.'));
    } finally {
      setIsLoading(false);
    }
  }, [isInitializing, user, isAuthorized, horizonDays, lookbackDays]);

  useEffect(() => {
    void loadAiData();
  }, [loadAiData]);

  if (!isInitializing && user && !isAuthorized) {
    return (
      <div>
        <PageHeader
          title="AI Business Insights"
          subtitle="Predictive sales forecasting, SKU demand, and anomaly alerts."
        />
        <EmptyState
          icon={<ShieldAlert className="h-6 w-6" />}
          title="Owner or Admin Access Required"
          description="AI business forecasting and financial anomaly detection are restricted to OWNER and ADMIN workspace roles."
          badge={<Badge tone="warning">RBAC Enforced</Badge>}
        />
      </div>
    );
  }

  const currency = forecast?.currencyCode ?? insights?.currencyCode ?? fallbackCurrency;
  const serviceOffline =
    (forecast && !forecast.aiServiceAvailable) || (insights && !insights.aiServiceAvailable);

  return (
    <div className="space-y-6">
      <PageHeader
        title="AI Business Insights & Forecasting"
        subtitle="Statistical demand forecasts, low-stock predictions, and anomaly detection over your business activity."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <select
              value={horizonDays}
              onChange={(e) => setHorizonDays(Number(e.target.value))}
              aria-label="Forecast horizon"
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700"
            >
              <option value={7}>7-day forecast</option>
              <option value={14}>14-day forecast</option>
              <option value={30}>30-day forecast</option>
            </select>
            <select
              value={lookbackDays}
              onChange={(e) => setLookbackDays(Number(e.target.value))}
              aria-label="Historical lookback window"
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700"
            >
              <option value={30}>30-day history</option>
              <option value={60}>60-day history</option>
              <option value={90}>90-day history</option>
            </select>
            <Button variant="secondary" onClick={() => void loadAiData()} disabled={isLoading}>
              <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
              Refresh
            </Button>
          </div>
        }
      />

      {error && (
        <div
          role="alert"
          className="flex items-center justify-between rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-800"
        >
          <span>{error}</span>
          <Button variant="secondary" onClick={() => void loadAiData()}>
            Retry
          </Button>
        </div>
      )}

      {isLoading ? (
        <Card>
          <CardBody className="py-12 text-center text-sm text-slate-500">
            Computing AI forecast and anomaly insights...
          </CardBody>
        </Card>
      ) : serviceOffline ? (
        <Card className="border-amber-200 bg-amber-50/70">
          <CardBody className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
            <div>
              <h3 className="text-sm font-semibold text-amber-950">
                AI Service Temporarily Unavailable
              </h3>
              <p className="mt-1 text-xs text-amber-900">
                {forecast?.serviceNotice ||
                  insights?.serviceNotice ||
                  'Could not reach the FastAPI AI engine. Core POS, invoicing, and reports remain unaffected.'}
              </p>
            </div>
          </CardBody>
        </Card>
      ) : (
        <>
          {forecast && (
            <Card>
              <CardHeader className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2">
                    <Sparkles className="h-4 w-4 text-brand-600" aria-hidden="true" />
                    <h3 className="text-base font-semibold text-slate-900">
                      Sales Revenue Forecast ({horizonDays} Days)
                    </h3>
                    <Badge
                      tone={
                        forecast.status === 'READY'
                          ? 'success'
                          : forecast.status === 'INSUFFICIENT_DATA'
                            ? 'warning'
                            : 'danger'
                      }
                    >
                      {forecast.status}
                    </Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-slate-500">
                    Data used: {forecast.dataPeriodUsed} ({forecast.dataPointsCount} days) • Forecast window:{' '}
                    {forecast.forecastPeriod}
                  </p>
                </div>
                {forecast.status === 'READY' && forecast.predictedTotalRevenue !== null && (
                  <div className="text-right">
                    <p className="text-xs text-slate-500">Estimated Total Revenue</p>
                    <p className="text-xl font-bold text-brand-700">
                      {formatCurrency(forecast.predictedTotalRevenue, currency)}
                    </p>
                  </div>
                )}
              </CardHeader>

              <CardBody className="space-y-4">
                {forecast.status === 'INSUFFICIENT_DATA' ? (
                  <div
                    role="note"
                    className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-900"
                  >
                    <p className="font-semibold">Insufficient Historical Data for Forecasting</p>
                    <p className="mt-1">
                      {forecast.insufficientDataReason ||
                        'At least 7 daily historical data points are required to produce reliable predictions.'}
                    </p>
                  </div>
                ) : (
                  <TrendLineChart
                    title="Predicted Revenue with 90% Confidence Bounds"
                    labels={forecast.predictions.map((p) => p.forecast_date)}
                    series={[
                      {
                        id: 'pred',
                        label: 'Estimated Revenue',
                        color: '#4f46e5',
                        values: forecast.predictions.map((p) => p.predicted_revenue),
                      },
                    ]}
                    confidenceBand={{
                      lower: forecast.predictions.map((p) => p.lower_bound),
                      upper: forecast.predictions.map((p) => p.upper_bound),
                    }}
                    valueFormatter={(v) => formatCurrency(v, currency)}
                  />
                )}

                <div className="rounded-lg bg-slate-50 p-3 text-xs text-slate-600">
                  <p>
                    <strong>Methodology:</strong> {forecast.methodology} •{' '}
                    <strong>Confidence:</strong> {forecast.confidenceLevel} •{' '}
                    <strong>Trend:</strong> {forecast.trendDirection}
                  </p>
                  {forecast.limitations.length > 0 && (
                    <ul className="mt-2 list-disc space-y-0.5 pl-4 text-[11px] text-slate-500">
                      {forecast.limitations.map((lim) => (
                        <li key={lim}>{lim}</li>
                      ))}
                    </ul>
                  )}
                </div>
              </CardBody>
            </Card>
          )}

          {insights && (
            <div className="grid gap-6 lg:grid-cols-12">
              <Card className="lg:col-span-6">
                <CardHeader>
                  <h3 className="text-sm font-semibold text-slate-900">
                    Intelligent Business Insights
                  </h3>
                  <p className="text-xs text-slate-500">
                    Sales trend: {insights.salesTrendDirection}
                    {insights.salesTrendPercent !== null ? ` (${insights.salesTrendPercent}%)` : ''}
                  </p>
                </CardHeader>
                <CardBody>
                  {insights.insights.length === 0 ? (
                    <p className="text-xs text-slate-500">No insights generated for this window.</p>
                  ) : (
                    <ul className="space-y-3">
                      {insights.insights.map((item, idx) => (
                        <li
                          key={item.code + idx}
                          className="rounded-lg border border-slate-200 p-3 text-xs"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <span className="font-semibold text-slate-900">{item.title}</span>
                            <Badge
                              tone={
                                item.severity === 'CRITICAL'
                                  ? 'danger'
                                  : item.severity === 'WARNING'
                                    ? 'warning'
                                    : 'brand'
                              }
                            >
                              {item.severity}
                            </Badge>
                          </div>
                          <p className="mt-1 text-slate-600">{item.message}</p>
                          {item.supporting_metric && (
                            <p className="mt-1 font-mono text-[11px] text-slate-500">
                              Metric: {item.supporting_metric}
                            </p>
                          )}
                        </li>
                      ))}
                    </ul>
                  )}
                </CardBody>
              </Card>

              <Card className="lg:col-span-6">
                <CardHeader>
                  <h3 className="text-sm font-semibold text-slate-900">
                    Revenue & Expense Anomaly Detection
                  </h3>
                </CardHeader>
                <CardBody>
                  {!insights.anomalyDetectionReady ? (
                    <div className="flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs text-slate-600">
                      <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                      <span>
                        {insights.anomalyInsufficientReason ||
                          'At least 14 days of history are needed for anomaly detection.'}
                      </span>
                    </div>
                  ) : insights.anomalies.length === 0 ? (
                    <p className="text-xs text-slate-500">
                      No statistically significant anomalies (|z-score| ≥ 2.0) detected in this window.
                    </p>
                  ) : (
                    <ul className="space-y-2.5 text-xs">
                      {insights.anomalies.map((a, idx) => (
                        <li
                          key={a.anomaly_date + a.metric + idx}
                          className="rounded-lg border border-amber-200 bg-amber-50/50 p-3"
                        >
                          <div className="flex items-center justify-between">
                            <span className="font-semibold text-slate-900">
                              {a.anomaly_date} — {a.metric} ({a.direction})
                            </span>
                            <Badge tone={a.severity === 'HIGH' ? 'danger' : 'warning'}>
                              z = {a.z_score}
                            </Badge>
                          </div>
                          <p className="mt-1 text-slate-700">{a.summary}</p>
                        </li>
                      ))}
                    </ul>
                  )}
                </CardBody>
              </Card>
            </div>
          )}

          {forecast && forecast.productPredictions.length > 0 && (
            <Card>
              <CardHeader>
                <h3 className="text-sm font-semibold text-slate-900">
                  SKU Demand & Stockout Predictions
                </h3>
                <p className="text-xs text-slate-500">
                  Estimated daily demand and suggested reorder quantities based on recent outbound velocity.
                </p>
              </CardHeader>
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                  <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3">Product</th>
                      <th className="px-4 py-3 text-right">Stock</th>
                      <th className="px-4 py-3 text-right">Avg Daily Demand</th>
                      <th className="px-4 py-3 text-right">Est. Days Left</th>
                      <th className="px-4 py-3">Risk</th>
                      <th className="px-4 py-3 text-right">Suggested Reorder</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 bg-white">
                    {forecast.productPredictions.map((p) => (
                      <tr key={p.product_ref}>
                        <td className="px-4 py-3">
                          <div className="font-medium text-slate-900">{p.product_name}</div>
                          <div className="font-mono text-xs text-slate-500">{p.sku}</div>
                        </td>
                        <td className="px-4 py-3 text-right font-medium text-slate-900">
                          {p.current_stock}
                        </td>
                        <td className="px-4 py-3 text-right text-slate-700">
                          {p.avg_daily_demand !== null ? p.avg_daily_demand : '—'}
                        </td>
                        <td className="px-4 py-3 text-right text-slate-700">
                          {p.estimated_days_to_stockout !== null
                            ? `${p.estimated_days_to_stockout}d`
                            : '—'}
                        </td>
                        <td className="px-4 py-3">
                          <Badge tone={RISK_BADGE[p.low_stock_risk] ?? 'neutral'}>
                            {p.low_stock_risk}
                          </Badge>
                        </td>
                        <td className="px-4 py-3 text-right font-semibold text-slate-900">
                          {p.recommended_reorder_qty}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Card>
          )}
        </>
      )}
    </div>
  );
}
