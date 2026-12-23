import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { expect, test, type Page } from '@playwright/test';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SCREENSHOTS = path.resolve(__dirname, '..', '..', 'docs', 'screenshots');

/** Unique suffix so repeated runs do not collide on email or claim data. */
const RUN_ID = `${Date.now()}`;

async function shot(page: Page, name: string): Promise<void> {
  await page.screenshot({ path: path.join(SCREENSHOTS, `${name}.png`), fullPage: true });
}

async function login(page: Page, role: 'Admin' | 'Agent' | 'Customer'): Promise<void> {
  await page.goto('/login');
  await page.getByTestId(`demo-${role.toLowerCase()}`).click();
  await page.getByTestId('login-submit').click();
  await expect(page.getByTestId('current-user-name')).toBeVisible();
}

async function logout(page: Page): Promise<void> {
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByTestId('login-submit')).toBeVisible();
}

test.describe('Enterprise Insurance Management System - browser journeys', () => {
  test('customer registers, buys a policy, adds nominees, pays premium and submits a claim', async ({ page }) => {
    // ---------- Registration ----------
    await page.goto('/register');
    await page.getByTestId('register-fullname').fill('Kavya Deshmukh');
    await page.getByTestId('register-email').fill(`kavya.${RUN_ID}@example.com`);
    await page.getByTestId('register-phone').fill('+91-9876543210');
    await page.getByTestId('register-dob').fill('1993-06-15');
    await page.getByTestId('register-password').fill('Passw0rd1');
    await page.getByTestId('register-confirm').fill('Passw0rd1');
    await page.getByTestId('register-submit').click();

    // New customers land on their (empty) policies page
    await expect(page).toHaveURL(/\/policies$/);
    await expect(page.getByRole('heading', { name: 'My policies' })).toBeVisible();
    await expect(page.getByTestId('current-user-name')).toHaveText('Kavya Deshmukh');

    // Registering with the same email again fails with a clear message
    await logout(page);
    await page.goto('/register');
    await page.getByTestId('register-fullname').fill('Kavya Again');
    await page.getByTestId('register-email').fill(`kavya.${RUN_ID}@example.com`);
    await page.getByTestId('register-dob').fill('1993-06-15');
    await page.getByTestId('register-password').fill('Passw0rd1');
    await page.getByTestId('register-confirm').fill('Passw0rd1');
    await page.getByTestId('register-submit').click();
    await expect(page.getByText('An account with this email already exists')).toBeVisible();

    // ---------- Login as the seeded customer (screenshot of the login page) ----------
    await page.goto('/login');
    await page.getByTestId('demo-customer').click();
    await shot(page, 'login');
    await page.getByTestId('login-submit').click();
    await expect(page).toHaveURL(/\/policies$/);
    await expect(page.getByTestId('policies-table')).toBeVisible();
    await shot(page, 'customer-policies');

    // ---------- Premium calculation and buying a policy ----------
    await page.goto('/plans');
    await expect(page.getByTestId('plan-card-HEALTH-FAMILY-CARE')).toBeVisible();
    await page.getByTestId('plan-quote-HEALTH-FAMILY-CARE').click();
    await expect(page.getByRole('dialog')).toBeVisible();

    // Seeded customer Rohan was born 1994-03-10, so age 32 is pre-filled -> 31-40 band (x1.15)
    await expect(page.getByTestId('quote-age')).toHaveValue('32');
    await page.getByTestId('quote-coverage').fill('500000');
    await page.getByTestId('quote-term').fill('1');
    await page.getByTestId('quote-risk').selectOption('LOW');
    await page.getByTestId('quote-submit').click();

    const breakdown = page.getByTestId('premium-breakdown');
    await expect(breakdown).toBeVisible();
    await expect(breakdown).toContainText('8,500.00');
    await expect(breakdown).toContainText('11,534.50');
    await shot(page, 'premium-breakdown');

    // Buy button is enabled only while the quote matches the inputs
    await page.getByTestId('quote-buy').click();
    await expect(page).toHaveURL(/\/policies\/\d+$/);
    const policyUrl = page.url();
    const policyId = Number(policyUrl.split('/').pop());
    expect(policyId).toBeGreaterThan(0);

    await expect(page.getByText('Policy issued successfully')).toBeVisible();
    await expect(page.getByRole('heading', { level: 1 })).toContainText('POL-');
    await expect(page.getByTestId('premium-breakdown')).toContainText('11,534.50');
    await expect(page.getByTestId('nominee-total')).toContainText('no nominees added');

    // ---------- Nominees: 60% then 40% ----------
    await page.getByTestId('add-nominee').click();
    await page.getByTestId('nominee-name').fill('Meera Raut');
    await page.getByTestId('nominee-relationship').fill('Mother');
    await page.getByTestId('nominee-dob').fill('1962-02-01');
    await page.getByTestId('nominee-share').fill('60');
    await page.getByTestId('nominee-save').click();
    await expect(page.getByTestId('nominees-table')).toContainText('Meera Raut');
    await expect(page.getByTestId('nominee-total')).toContainText('60%');
    await expect(page.getByTestId('nominee-total')).toContainText('incomplete');

    // Trying to add 50% more is blocked by the API validation and shown in the form
    await page.getByTestId('add-nominee').click();
    await page.getByTestId('nominee-name').fill('Aarav Raut');
    await page.getByTestId('nominee-relationship').fill('Father');
    await page.getByTestId('nominee-share').fill('50');
    await page.getByTestId('nominee-save').click();
    await expect(page.getByRole('dialog').or(page.locator('.inline-form'))).toContainText('cannot exceed 100%');

    // Fix the share to the remaining 40%
    await page.getByTestId('nominee-share').fill('40');
    await page.getByTestId('nominee-save').click();
    await expect(page.getByTestId('nominees-table')).toContainText('Aarav Raut');
    await expect(page.getByTestId('nominee-total')).toContainText('complete (100%)');

    // Claim is now allowed
    await expect(page.getByTestId('submit-claim-link')).toBeVisible();
    await shot(page, 'policy-detail');

    // ---------- Premium payment ----------
    await page.getByTestId('premium-method').selectOption('UPI');
    await page.getByTestId('pay-premium').click();
    await expect(page.getByRole('status').filter({ hasText: 'Premium payment of' })).toBeVisible();
    const paymentsTable = page.getByTestId('policy-payments-table');
    await expect(paymentsTable).toContainText('RCPT-');
    await expect(paymentsTable).toContainText('11,534.50');
    await expect(paymentsTable).toContainText('Premium');

    // ---------- Submit a claim ----------
    await page.getByTestId('submit-claim-link').click();
    await expect(page).toHaveURL(new RegExp(`/claims\\?policyId=${policyId}`));
    await page.getByTestId('new-claim-button').click();
    const claimForm = page.getByTestId('claim-form');
    await expect(claimForm).toBeVisible();
    await expect(page.getByTestId('claim-policy')).toHaveValue(String(policyId));
    await page.getByTestId('claim-type').selectOption('HOSPITALIZATION');
    await page.getByTestId('claim-amount').fill('20000');
    await page.getByTestId('claim-description').fill('Hospital admission for fever, 3 days');
    await page.getByTestId('claim-submit').click();
    await expect(page.getByRole('status').filter({ hasText: 'submitted' })).toBeVisible();

    const claimsTable = page.getByTestId('claims-table');
    await expect(claimsTable).toContainText('20,000.00');
    await expect(claimsTable).toContainText('Submitted');
    await shot(page, 'claims-customer');

    // The customer cannot review claims and cannot open the admin dashboard
    await expect(page.getByRole('button', { name: 'Start review' })).toHaveCount(0);
    await page.goto('/dashboard');
    await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();

    // Policy list lookup with pagination and filters still shows the new policy
    await page.goto('/policies');
    await page.getByTestId('policies-search').fill('POL-');
    await page.getByTestId('policies-category').selectOption('HEALTH');
    await page.getByTestId('policies-apply').click();
    await expect(page.getByTestId('policies-table')).toContainText('Health Family Care');

    // ---------- Agent reviews, approves and settles the claim ----------
    await logout(page);
    await page.getByTestId('login-email').fill('agent@insurance.local');
    await page.getByTestId('login-password').fill('Agent@123');
    await page.getByTestId('login-submit').click();
    await expect(page).toHaveURL(/\/policies$/);
    await expect(page.getByRole('heading', { name: 'Policies', exact: true })).toBeVisible();

    await page.goto('/claims');
    const agentClaims = page.getByTestId('claims-table');
    await expect(agentClaims).toContainText('Rohan Customer');
    const firstRow = agentClaims.locator('tbody tr').first();
    await expect(firstRow).toContainText('Submitted');

    await firstRow.getByRole('button', { name: 'Start review' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'UNDER_REVIEW' })).toBeVisible();
    await expect(agentClaims.locator('tbody tr').first()).toContainText('Under Review');

    await agentClaims.locator('tbody tr').first().getByRole('button', { name: 'Approve' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.getByTestId('modal-approved-amount').fill('18000');
    await page.getByTestId('modal-remarks').fill('Approved after discharge summary and bills');
    await page.getByTestId('modal-submit').click();
    await expect(page.getByRole('status').filter({ hasText: 'approved for' })).toBeVisible();
    await expect(agentClaims.locator('tbody tr').first()).toContainText('Approved');

    await shot(page, 'claims-review');

    await agentClaims.locator('tbody tr').first().getByRole('button', { name: 'Settle' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.getByTestId('modal-settle-method').selectOption('NET_BANKING');
    await page.getByTestId('modal-submit').click();
    await expect(page.getByRole('status').filter({ hasText: 'settled for' })).toBeVisible();
    await expect(agentClaims.locator('tbody tr').first()).toContainText('Settled');

    // Filter claims by status
    await page.getByTestId('claims-status-filter').selectOption('SETTLED');
    await expect(agentClaims.locator('tbody tr').first()).toContainText('Settled');
    await expect(agentClaims).toContainText('CLM-');

    // Payments page: ledger entry for the settlement is visible
    await page.goto('/payments');
    await expect(page.getByTestId('payments-table')).toContainText('Claim Settlement');
    await expect(page.getByTestId('payments-table')).toContainText('RCPT-');
    await shot(page, 'payments');

    // Agent cannot open admin-only pages
    await page.goto('/reports');
    await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();

    // ---------- Admin dashboard, reports and audit logs ----------
    await logout(page);
    await page.getByTestId('login-email').fill('admin@insurance.local');
    await page.getByTestId('login-password').fill('Admin@123');
    await page.getByTestId('login-submit').click();
    await expect(page).toHaveURL(/\/dashboard$/);
    await expect(page.getByRole('heading', { name: 'Admin dashboard' })).toBeVisible();

    const stats = page.getByTestId('dashboard-stats');
    await expect(stats).toContainText('Total policies');
    await expect(stats).toContainText('Premium collected');
    await expect(stats).toContainText('Claims settled');
    await expect(page.locator('.recharts-responsive-container').first()).toBeVisible();
    await expect(page.locator('.recharts-surface').first()).toBeVisible();
    await expect(page.getByRole('heading', { name: /Upcoming renewals/ })).toBeVisible();
    await page.waitForTimeout(800); // let the chart animation settle before the screenshot
    await shot(page, 'admin-dashboard');

    await page.getByRole('link', { name: 'Open reports' }).click();
    await expect(page.getByRole('heading', { name: /Reports/ })).toBeVisible();
    await expect(page.getByTestId('monthly-report-table')).toContainText('Total');
    await expect(page.locator('.recharts-surface').first()).toBeVisible();
    await page.waitForTimeout(800);
    await shot(page, 'reports');

    await page.goto('/audit-logs');
    await expect(page.getByRole('table')).toContainText('Claim Settled');
    await expect(page.getByRole('table')).toContainText('Policy Issued');
    await shot(page, 'audit-logs');
  });

  test('rejects a wrong password on the login page', async ({ page }) => {
    await page.goto('/login');
    await page.getByTestId('login-email').fill('customer@insurance.local');
    await page.getByTestId('login-password').fill('NotThePassword1');
    await page.getByTestId('login-submit').click();
    await expect(page.getByRole('alert')).toContainText('Invalid email or password');
    await expect(page).toHaveURL(/\/login$/);
  });
});
