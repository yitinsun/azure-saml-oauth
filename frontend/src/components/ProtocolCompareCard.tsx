import type { ReactNode } from 'react';

interface ProtocolCompareCardProps {
  title: string;
  children: ReactNode;
}

export function ProtocolCompareCard({ title, children }: ProtocolCompareCardProps) {
  return (
    <section className="card">
      <h2>{title}</h2>
      {children}
    </section>
  );
}
