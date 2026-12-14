import type { ReactNode } from 'react';
import { Badge } from '../components/ui/Badge';
import { EmptyState } from '../components/ui/EmptyState';
import { PageHeader } from '../components/ui/PageHeader';

interface ModulePlaceholderPageProps {
  title: string;
  subtitle: string;
  phaseLabel: string;
  description: string;
  icon: ReactNode;
}

export function ModulePlaceholderPage({
  title,
  subtitle,
  phaseLabel,
  description,
  icon,
}: ModulePlaceholderPageProps) {
  return (
    <div>
      <PageHeader title={title} subtitle={subtitle} />
      <EmptyState
        icon={icon}
        badge={<Badge tone="brand">{phaseLabel}</Badge>}
        title={`${title} Module Scheduled`}
        description={description}
      />
    </div>
  );
}
