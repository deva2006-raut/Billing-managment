import { Link } from 'react-router-dom';
import { Button } from '../components/ui/Button';
import { Card, CardBody } from '../components/ui/Card';

export function NotFoundPage() {
  return (
    <Card>
      <CardBody className="py-12 text-center">
        <p className="text-sm font-semibold uppercase tracking-wide text-brand-600">404</p>
        <h2 className="mt-2 text-2xl font-semibold text-slate-900">Page not found</h2>
        <p className="mt-2 text-sm text-slate-500">
          The requested SmartBiz route does not exist in the Phase 1 shell.
        </p>
        <div className="mt-6">
          <Link to="/">
            <Button>Return to Dashboard</Button>
          </Link>
        </div>
      </CardBody>
    </Card>
  );
}
