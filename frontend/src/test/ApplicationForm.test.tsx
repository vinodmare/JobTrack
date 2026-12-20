import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ApplicationForm, emptyApplicationValues, toInput, validateApplication } from '../components/ApplicationForm';

describe('validateApplication', () => {
  it('requires company and role title', () => {
    const errors = validateApplication(emptyApplicationValues);
    expect(errors.company).toBeDefined();
    expect(errors.roleTitle).toBeDefined();
  });
  it('rejects non-http URLs, bad salaries and an inverted salary range', () => {
    const base = { ...emptyApplicationValues, company: 'A', roleTitle: 'B' };
    expect(validateApplication({ ...base, jobUrl: 'javascript:alert(1)' }).jobUrl).toBeDefined();
    expect(validateApplication({ ...base, jobUrl: 'https://example.com/x' }).jobUrl).toBeUndefined();
    expect(validateApplication({ ...base, salaryMin: '-5' }).salaryMin).toBeDefined();
    expect(validateApplication({ ...base, salaryMax: '12.5' }).salaryMax).toBeDefined();
    expect(validateApplication({ ...base, salaryMin: '200', salaryMax: '100' }).salaryMax).toMatch(/at least the minimum/);
    expect(validateApplication({ ...base, salaryMin: '100', salaryMax: '100' })).toEqual({});
  });
  it('toInput trims text and turns empty optional fields into null', () => {
    const input = toInput({ ...emptyApplicationValues, company: '  Acme ', roleTitle: ' Dev', salaryMin: '90000' });
    expect(input).toMatchObject({ company: 'Acme', roleTitle: 'Dev', jobUrl: null, location: null, salaryMin: 90000, salaryMax: null, notes: null });
  });
  it('requires follow-up on or after the application date and normalizes comma-separated tags', () => {
    const base = { ...emptyApplicationValues, company: 'Acme', roleTitle: 'Engineer' };
    expect(validateApplication({ ...base, appliedDate: '2026-04-10', nextFollowUpDate: '2026-04-09' }).nextFollowUpDate)
      .toMatch(/on or after/);
    expect(toInput({ ...base, tags: ' Java, referral,Java ' })).toMatchObject({ tags: ['Java', 'referral'], source: 'MANUAL' });
  });
});

describe('<ApplicationForm />', () => {
  it('shows accessible errors, focuses the first invalid field, and does not submit', async () => {
    const onSubmit = vi.fn();
    render(<ApplicationForm submitLabel="Save" onSubmit={onSubmit} />);
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));

    const company = screen.getByLabelText(/^Company/);
    expect(company).toHaveAttribute('aria-invalid', 'true');
    expect(company).toHaveAccessibleDescription('Company is required');
    expect(screen.getByText('Role title is required')).toBeInTheDocument();
    await vi.waitFor(() => expect(company).toHaveFocus());
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('submits normalised values once valid and clears the error as the user fixes it', async () => {
    const onSubmit = vi.fn();
    render(<ApplicationForm submitLabel="Save" onSubmit={onSubmit} />);
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await userEvent.type(screen.getByLabelText(/^Company/), 'Acme');
    expect(screen.queryByText('Company is required')).not.toBeInTheDocument();
    await userEvent.type(screen.getByLabelText(/^Role title/), 'Engineer');
    await userEvent.selectOptions(screen.getByLabelText(/^Status/), 'APPLIED');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({ company: 'Acme', roleTitle: 'Engineer', status: 'APPLIED', salaryMin: null }));
  });

  it('displays field errors returned by the server', () => {
    render(<ApplicationForm submitLabel="Save" serverErrors={{ jobUrl: 'must be an http(s) URL' }} onSubmit={() => {}} />);
    expect(screen.getByText('must be an http(s) URL')).toBeInTheDocument();
  });
});
