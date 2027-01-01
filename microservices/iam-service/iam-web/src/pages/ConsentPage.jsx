import React from 'react';
import { Check, ShieldCheck } from 'lucide-react';
import { useLanguage } from '../context/LanguageContext';

const scopeDescriptions = {
  openid: {
    en: ['Sign you in', 'Confirm your identity to the application.'],
    km: ['ចូលគណនីរបស់អ្នក', 'បញ្ជាក់អត្តសញ្ញាណរបស់អ្នកទៅកាន់កម្មវិធី។'],
  },
  profile: {
    en: ['View your profile', 'Access basic profile information.'],
    km: ['មើលប្រវត្តិរូប', 'ចូលមើលព័ត៌មានប្រវត្តិរូបមូលដ្ឋាន។'],
  },
  email: {
    en: ['View your email address', 'Access the email address on your account.'],
    km: ['មើលអាសយដ្ឋានអ៊ីមែល', 'ចូលមើលអាសយដ្ឋានអ៊ីមែលក្នុងគណនីរបស់អ្នក។'],
  },
  'customer.read': {
    en: ['Read your customer profile', 'View customer details associated with your account.'],
    km: ['អានប្រវត្តិរូបអតិថិជន', 'មើលព័ត៌មានអតិថិជនដែលភ្ជាប់ជាមួយគណនីរបស់អ្នក។'],
  },
  'orders.read': {
    en: ['Read your orders', 'View order history associated with your account.'],
    km: ['អានការបញ្ជាទិញ', 'មើលប្រវត្តិការបញ្ជាទិញដែលភ្ជាប់ជាមួយគណនីរបស់អ្នក។'],
  },
};

export default function ConsentPage() {
  const { locale } = useLanguage();
  const params = new URLSearchParams(window.location.search);
  const clientId = params.get('client_id') || '';
  const state = params.get('state') || '';
  const scopes = [...new Set((params.get('scope') || '').split(/\s+/).filter(Boolean))];
  const isValidRequest = Boolean(clientId && state && scopes.length);
  const isStorefront = clientId === 'ecommerce-storefront';
  const appName = isStorefront ? 'ISTAD Market' : clientId;

  return (
    <main className="min-h-screen bg-slate-50 dark:bg-slate-950 flex items-center justify-center px-4 py-10 text-slate-800 dark:text-slate-100">
      <section className="w-full max-w-xl overflow-hidden rounded-3xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900 shadow-xl shadow-slate-200/50 dark:shadow-none">
        <div className="border-b border-slate-100 dark:border-slate-800 px-7 py-6 sm:px-9">
          <div className="flex items-center gap-3">
            <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-indigo-100 text-indigo-700 dark:bg-indigo-950 dark:text-indigo-300">
              <ShieldCheck size={25} aria-hidden="true" />
            </span>
            <div>
              <p className="text-sm font-bold text-slate-900 dark:text-white">ISTAD Identity &amp; Access</p>
              <p className="text-xs text-slate-500 dark:text-slate-400">
                {locale === 'km' ? 'ការអនុញ្ញាត OAuth' : 'OAuth authorization'}
              </p>
            </div>
          </div>
        </div>

        <div className="px-7 py-8 sm:px-9">
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900 dark:text-white">
            {locale === 'km' ? 'អនុញ្ញាតឲ្យកម្មវិធីចូលប្រើគណនី?' : 'Application access'}
          </h1>
          {isValidRequest ? (
            <>
              <p className="mt-3 text-sm leading-6 text-slate-600 dark:text-slate-300">
                {locale === 'km'
                  ? `${appName} ស្នើសុំការអនុញ្ញាតខាងក្រោម។ ពិនិត្យមើលសិទ្ធិ មុនពេលបន្ត។`
                  : `${appName} is requesting the access below. Review the permissions before continuing.`}
              </p>

              <form action="/oauth2/authorize" method="post" className="mt-6">
                <input type="hidden" name="client_id" value={clientId} />
                <input type="hidden" name="state" value={state} />
                {scopes.includes('openid') && <input type="hidden" name="scope" value="openid" />}

                <ul className="divide-y divide-slate-100 rounded-2xl border border-slate-200 dark:divide-slate-800 dark:border-slate-700">
                  {scopes.map((scope) => {
                    const copy = scopeDescriptions[scope] || {
                      en: [scope, `Allow ${appName} to access the ${scope} permission.`],
                      km: [scope, `អនុញ្ញាតឲ្យ ${appName} ប្រើសិទ្ធិ ${scope}។`],
                    };
                    const [title, description] = copy[locale === 'km' ? 'km' : 'en'];
                    const required = scope === 'openid';

                    return (
                      <li key={scope} className="flex items-start gap-3 px-4 py-4">
                        {required ? (
                          <span className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded border border-indigo-600 bg-indigo-600 text-white">
                            <Check size={14} aria-hidden="true" />
                          </span>
                        ) : (
                          <input
                            type="checkbox"
                            name="scope"
                            value={scope}
                            defaultChecked
                            aria-label={title}
                            className="mt-1 h-4 w-4 shrink-0 accent-indigo-600"
                          />
                        )}
                        <span>
                          <span className="block text-sm font-semibold text-slate-900 dark:text-white">{title}</span>
                          <span className="mt-1 block text-xs leading-5 text-slate-500 dark:text-slate-400">{description}</span>
                          <span className="mt-1 block font-mono text-[11px] text-slate-400">{scope}</span>
                        </span>
                      </li>
                    );
                  })}
                </ul>

                <button
                  type="submit"
                  className="mt-6 w-full rounded-xl bg-indigo-600 px-4 py-3 text-sm font-semibold text-white shadow-md shadow-indigo-600/20 transition hover:bg-indigo-700 focus:outline-none focus:ring-2 focus:ring-indigo-500 focus:ring-offset-2"
                >
                  {locale === 'km' ? 'អនុញ្ញាត និងបន្ត' : 'Authorize access'}
                </button>
              </form>
              <p className="mt-4 text-center text-xs text-slate-500 dark:text-slate-400">
                {locale === 'km'
                  ? 'អ្នកអាចដកសិទ្ធិដែលមិនចង់ផ្តល់ មុនពេលបន្ត។'
                  : 'You can uncheck any permission you do not want to grant.'}
              </p>
            </>
          ) : (
            <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 dark:border-rose-900 dark:bg-rose-950/40 dark:text-rose-200">
              {locale === 'km'
                ? 'សំណើអនុញ្ញាតមិនពេញលេញទេ។ សូមចាប់ផ្តើមចូលកម្មវិធីម្តងទៀត។'
                : 'This authorization request is incomplete. Return to the application and try again.'}
            </div>
          )}
        </div>
      </section>
    </main>
  );
}
