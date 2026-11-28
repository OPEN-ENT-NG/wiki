import { render, screen } from '@testing-library/react';
import { H5PPrintCard } from './H5PPrintCard';

vi.mock('@edifice.io/react', () => ({
  useEdificeClient: () => ({ appCode: 'wiki' }),
}));

vi.mock('react-i18next', () => ({
  useTranslation: () => ({ t: (key: string) => key }),
}));

const ID = '0b7c1c52-6f0e-4c35-9a53-6a6b3e0e8f11';

describe('H5PPrintCard', () => {
  test('shows the mention and the link to the activity', () => {
    render(<H5PPrintCard node={{ attrs: { contentId: ID } }} />);

    expect(screen.getByText('wiki.h5p.print.title')).toBeInTheDocument();
    expect(screen.getByRole('link')).toHaveAttribute(
      'href',
      `${window.location.origin}/h5p/embed/${ID}`,
    );
  });

  test('shows no link when the id is missing or malformed', () => {
    const { rerender } = render(
      <H5PPrintCard node={{ attrs: { contentId: null } }} />,
    );
    expect(screen.queryByRole('link')).toBeNull();

    rerender(<H5PPrintCard node={{ attrs: { contentId: '../x' } }} />);
    expect(screen.queryByRole('link')).toBeNull();
    expect(screen.getByText('wiki.h5p.print.title')).toBeInTheDocument();
  });
});
