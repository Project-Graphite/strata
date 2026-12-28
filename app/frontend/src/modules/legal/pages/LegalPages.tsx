import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { TextLink } from '../../../ui';
import { useAuth } from '../../../shared/session/auth';
import { Page, Section } from '../../../shared/components/Page';
import { repositoryUrl, securityPolicyUrl } from '../../../shared/lib/project-links';

function LegalPage({ children, path, title }: { children: ReactNode; path: string; title: string }) {
  const auth = useAuth();
  if (auth.user) return <Navigate replace to={`/settings/legal/${path}`} />;
  return (
    <Page title={title}>
      <div className="grid max-w-narrow gap-8">{children}</div>
    </Page>
  );
}

function External({ children, href }: { children: ReactNode; href: string }) {
  return (
    <TextLink external href={href}>
      {children}
    </TextLink>
  );
}

export function PrivacyPage() {
  return (
    <LegalPage path="privacy" title="Privacy">
      <Privacy />
    </LegalPage>
  );
}

export function TermsPage() {
  return (
    <LegalPage path="terms" title="Terms">
      <Terms />
    </LegalPage>
  );
}

export function Privacy({ level }: { level?: 2 | 3 }) {
  return (
    <>
      <Section level={level} title="What is stored">
        <p className="m-0 text-muted">
          Strata stores your email address, handle, display name and time zone. If you set a password,
          Strata stores a salted hash made with a slow hashing algorithm. Each signed-in device
          stores a sign-in cookie that scripts cannot read. The cookie expires after 30 days. The
          server stores only its hash.
        </p>
        <p className="m-0 text-muted">
          Strata emails you verification links, password reset links and security notices. The links
          expire. The server stores only a hash of each link.
        </p>
        <p className="m-0 text-muted">
          Everything you add, such as tasks, events, pages, boards, bookmarks and spending, and the
          files you upload.
        </p>
        <p className="m-0 text-muted">
          A security log of sign-ins, password changes and other account events, including changes
          to share links, page access, webhooks and space roles, which you can see in Settings.
        </p>
        <p className="m-0 text-muted">
          For sign-ins and account security events, Strata records the browser family, such as Firefox,
          and a hash of the network address made with a secret salt. It never records the address
          itself in these logs. The server logs the same details for sign-in requests and refused
          requests.
        </p>
      </Section>
      <Section level={level} title="Who can see it">
        <p className="m-0 text-muted">
          You can see your content. Members of a space can see what you share there. Anyone with a share
          link can see the linked item. Administrators can see account names, handles and email
          addresses to handle abuse. They cannot read private content. One system manager
          appointed on the server chooses the administrators.
        </p>
        <p className="m-0 text-muted">
          Only you can see your spending accounts, cards, transactions, budgets and captured messages.
          Space members have no access to them.
        </p>
      </Section>
      <Section level={level} title="The Android app">
        <p className="m-0 text-muted">
          The app uses Android notification access to read transaction messages. Reading starts only after
          you connect the phone and select at least one app or sender. The app reads
          notifications only from selected bank, wallet and payment apps and texts only from
          listed senders. It ignores everything else.
        </p>
        <p className="m-0 text-muted">
          For each matching message it sends the sender, the text and the time it arrived. Messages
          waiting for a connection stay in encrypted storage on the phone.
        </p>
        <p className="m-0 text-muted">
          The app can also read past texts from your listed senders, up to 90 days back, but only
          after you allow SMS access and ask it to.
        </p>
        <p className="m-0 text-muted">
          To connect a phone, enter your password and, if enabled, a two-step code. The phone gets a key
          that can only send messages to your account. It expires after 90 days. The server
          stores only its hash. Revoke it at any time in Settings under Developer.
        </p>
      </Section>
      <Section level={level} title="Captured messages">
        <p className="m-0 text-muted">
          Strata discards non-transaction messages and messages from senders or merchants you ignore
          without storing them. Before storage, Strata encrypts message text with a key kept
          outside the database. It encrypts extracted details such as amounts, merchants and the
          last four card digits the same way while it keeps the message. A background task
          encrypts details older versions stored as plain text. Once recorded, transaction
          details are stored with your spending just like manual entries.
        </p>
        <p className="m-0 text-muted">
          After 90 days the text is deleted. A message that became a transaction keeps its link to
          that transaction; one that did not is deleted entirely.
        </p>
        <p className="m-0 text-muted">
          If you select Report an error and leave the box ticked, Strata saves a copy to improve message
          recognition. It replaces amounts, card digits, names, phone numbers, account handles
          and long numbers with samples. Administrators can read these copies. Strata deletes
          them with your account.
        </p>
      </Section>
      <Section level={level} title="How long it is kept">
        <p className="m-0 text-muted">
          Sign-in cookies last 30 days. Phone connections last 90 days. The security log keeps sign-in and
          account security events for 365 days and other events for 90 days. After account
          deletion, Strata keeps a deletion record for 365 days with the internal account ID,
          hashed address and browser family. Strata deletes captured message text after 90 days
          and permanently deletes items after 30 days in the trash. Other content stays until you
          delete it or your account. Contributions to shared spaces stay with those spaces.
        </p>
      </Section>
      <Section level={level} title="Google">
        <p className="m-0 text-muted">
          Strata requests each Google permission only when you use the relevant feature. Google sign-in
          shares your Google account ID, name and email address solely to sign you in. For Google
          Calendar, Strata lists your calendars so you can choose which to sync. Strata reads
          events from selected calendars for your Agenda and sends event additions, edits and
          deletions to the Google calendar you select for new events. For Google Drive, Strata
          opens only files you choose in Google’s file picker and copies them into your Strata
          files.
        </p>
        <p className="m-0 text-muted">
          Google’s access key is stored encrypted. Events and files brought in from Google are
          kept like anything else you add. Strata never shares, sells or uses Google data for ads,
          and no person reads it unless you ask, it is needed for security, or the law requires it.
          Unlinking Google in Settings → Security, or deleting your account, revokes Strata’s
          access and moves the events it brought in from Google to the trash; files you imported stay
          until you delete them. You can also remove Strata’s access from your Google Account.
        </p>
        <p className="m-0 text-muted">
          Strata’s use and transfer to any other app of information received from Google APIs
          will adhere to the{' '}
          <External href="https://developers.google.com/terms/api-services-user-data-policy">Google API Services User Data Policy</External>,
          including the Limited Use requirements.
        </p>
      </Section>
      <Section level={level} title="Other services">
        <p className="m-0 text-muted">
          There are no ads, no analytics and no tracking cookies. The only third-party script is
          Google’s file picker, which loads when you choose to import from Google Drive.
        </p>
        <p className="m-0 text-muted">
          Email is sent through an SMTP provider, which receives the address and the message: account
          and security notices, invitations and the notification emails you switch on.
        </p>
        <p className="m-0 text-muted">
          When you set or change a password, Strata sends the first 5 characters of its SHA-1 hash to
          Have I Been Pwned to check it against known data breaches. The password itself is never sent.
        </p>
        <p className="m-0 text-muted">
          For the weather widget, Open-Meteo receives the place name you search for and the chosen
          place’s coordinates, rounded to one decimal place. These requests come from the Strata server,
          not from your device.
        </p>
        <p className="m-0 text-muted">
          The Strata server also fetches the web addresses you give it, so those sites receive its
          requests: bookmarks and link cards, recipes you import, news feeds and calendars you follow.
          A webhook sends details of the changes you chose to the address you set.
        </p>
        <p className="m-0 text-muted">
          Exchange rates come from the European Central Bank and the Central Bank of Egypt, or from
          open.er-api.com when the latter cannot be reached. Nothing about you is sent.
        </p>
        <p className="m-0 text-muted">
          Browser notifications use a push service run by Google, Mozilla, Apple or Microsoft. The Android
          app uses Google’s push service. Notification content is encrypted so the service cannot
          read it.
        </p>
        <p className="m-0 text-muted">
          A YouTube video in a page loads from YouTube’s no-cookie address, so YouTube receives your
          network address. An event’s location links to OpenStreetMap, which is contacted only if you
          follow the link. The Android app asks GitHub for new versions and downloads updates from it.
        </p>
        <p className="m-0 text-muted">
          If error reporting is on, Strata reports unexpected server errors to Sentry. Reports include the
          error, the failing address without its query string, request headers without cookies or
          sign-in tokens, a request ID and your internal account ID. They never include your
          email address, what you sent or anything you wrote.
        </p>
      </Section>
      <Section level={level} title="Your control">
        <p className="m-0 text-muted">
          In Settings, go to Your data to download just your account details as JSON. In Spending, export
          transactions as CSV. Use the page menu to export Markdown or the board menu to export
          an image. Download files from Files. To follow events in another calendar, use the
          private link in Agenda under Calendars. There is no export for tasks, bookmarks or the
          entire workspace.
        </p>
        <p className="m-0 text-muted">
          Strata immediately deletes your account, personal items, files and any spaces where you’re
          the only member from its database. It keeps the deletion record described above. Backup
          copies expire as backups rotate. Your contributions to spaces with other members stay there.
        </p>
      </Section>
      <Section level={level} title="Contact">
        <p className="m-0 text-muted">
          Strata is open source at <External href={repositoryUrl}>GitHub</External>. Report a security
          problem through the <External href={securityPolicyUrl}>Project Graphite security policy</External>.
        </p>
      </Section>
    </>
  );
}

export function Terms({ level }: { level?: 2 | 3 }) {
  return (
    <>
      <Section level={level} title="The service">
        <p className="m-0 text-muted">
          Strata is a free personal workspace built by Project Graphite. It is provided as is, without
          any warranty, and may change, pause or stop. Keep your own copy of anything important: you can
          export transactions as CSV and pages as Markdown, and download your files. There is no single
          export of everything.
        </p>
      </Section>
      <Section level={level} title="Your account">
        <p className="m-0 text-muted">
          You need a verified email address to use Strata. Keep your password to yourself. You are
          responsible for what happens in your account and in the spaces you share.
        </p>
      </Section>
      <Section level={level} title="Fair use">
        <p className="m-0 text-muted">
          Do not use Strata to break the law, harass people, send spam, store material you have no
          right to, or overload or probe the service. Accounts that do may be suspended or removed.
          Storage and usage limits keep the service fast for everyone.
        </p>
      </Section>
      <Section level={level} title="Your content">
        <p className="m-0 text-muted">
          What you put in Strata stays yours. Strata only stores and shows it so the service works for
          you and the people you share it with.
        </p>
      </Section>
      <Section level={level} title="The code">
        <p className="m-0 text-muted">
          The source is MIT-licensed at <External href={repositoryUrl}>GitHub</External>.
        </p>
      </Section>
    </>
  );
}
