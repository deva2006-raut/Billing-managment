import type { ReactNode } from 'react';
import { Card, CardBody } from './Card';

interface EmptyStateProps {
  icon: ReactNode;
  title: string;
  description: string;
  badge?: ReactNode;
}

export function EmptyState({ icon, title, description, badge }: EmptyStateProps) {
  return (
    <Card>
      <CardBody className="flex flex-col items-center justify-center py-14 text-center">
        <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-brand-50 text-brand-600">
          {icon}
        </div>
        {badge && <div className="mb-2">{badge}</div>}
        <h3 className="text-lg font-semibold text-slate-900">{title}</h3>
        <p className="mt-2 max-w-md text-sm text-slate-500">{description}</p>
      </CardBody>
    </Card>
  );
}
