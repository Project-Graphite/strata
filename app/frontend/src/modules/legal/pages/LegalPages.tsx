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
          Your account details: email address, handle, display name, time zone and, if you set one, a
          salted, slow hash of your password. Each signed-in device holds a sign-in cookie that scripts cannot
          read. The server keeps only a hash of it, and it stops working after 30 days.
        </p>
        <p className="m-0 text-muted">
          Your email address receives verification links, password resets and security notices.
          Those links expire, and the server keeps only a hash of each.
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
          Sign-in and account security events also store the browser family, such as Firefox, and a
          hash of the network address made with a secret salt, never the address itself. The
          server’s logs of sign-in requests and refused requests record the same two things.
        </p>
      </Section>
      <Section level={level} title="Who can see it">
        <p className="m-0 text-muted">
          You, and the members of the spaces you share it with. Anyone you give a share link can see
          the item it links to. Administrators can see account names, handles and email addresses to
          deal with abuse, but they cannot read your private content. One system manager, appointed
          on the server itself, chooses the administrators.
        </p>
        <p className="m-0 text-muted">
          Spending is private to you. Accounts, cards, transactions, budgets and captured messages
          belong to your account only, so members of the spaces you share never see them.
        </p>
      </Section>
      <Section level={level} title="The Android app">
        <p className="m-0 text-muted">
          The app reads transaction messages through Android’s notification access. It looks only at
          notifications from the bank, wallet and payment apps you switch on, and at texts from the
          senders you list. Everything else is ignored, and nothing is read until you connect the
          phone and choose at least one app or sender.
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
          Connecting a phone needs your password, and a two-step code if you use one. The phone gets
          a key that can only send messages to your account. It lasts 90 days, the server
          keeps only a hash of it, and you can revoke it at any time in Settings, Developer.
        </p>
      </Section>
      <Section level={level} title="Captured messages">
        <p className="m-0 text-muted">
          The text of each message is encrypted before it is stored, with a key kept outside the
          database. The details read from it, such as the amount, the merchant and a card’s last four
          digits, are encrypted the same way while the message is kept; messages stored by earlier
          versions with these details in the clear are encrypted by a background task. Once a
          message becomes a transaction, those details are stored with your spending like anything
          you enter yourself. Messages that are
          not transactions, or that come from a sender or merchant you chose to ignore, are dropped
          without being stored.
        </p>
        <p className="m-0 text-muted">
          After 90 days the text is deleted. A message that became a transaction keeps its link to
          that transaction; one that did not is deleted entirely.
        </p>
        <p className="m-0 text-muted">
          When you choose Report a wrong reading and leave the box ticked, Strata saves a copy of that
          message with amounts, card
          digits, names, phone numbers, account handles and long numbers replaced by samples, so the
          parser can be improved. Administrators can read these copies. They are deleted with your
          account.
        </p>
      </Section>
      <Section level={level} title="How long it is kept">
        <p className="m-0 text-muted">
          Sign-in cookies last 30 days and phone connections 90 days. The security log keeps sign-in
          and account security events for 365 days and other events for 90 days. When an account
          is deleted, a note of the deletion with the account’s internal id, the hashed address and
          the browser family is kept for 365 days. Captured message text is deleted after 90 days,
          and anything in the trash is deleted for good after 30 days. What you add stays until you
          delete it or your account. What you add to a shared space stays with the space.
        </p>
      </Section>
      <Section level={level} title="Google">
        <p className="m-0 text-muted">
          Strata asks for each Google permission only when you use the feature that needs it.
          Signing in with Google gives Strata your Google account’s id, name and email address,
          used only to sign you in. With Google Calendar, Strata lists your calendars so you can
          choose which to sync, reads the events in the ones you choose to show them in your Agenda,
          and writes the events you create, change or delete in Strata to the Google calendar you pick
          for new events. With Google Drive, Strata opens only the files you pick in Google’s
          file picker and copies them into your Strata files.
        </p>
        <p className="m-0 text-muted">
          Google’s access key is stored encrypted. Events and files brought in from Google are
          kept like anything else you add. Strata never shares, sells or uses Google data for ads,
          and no person reads it unless you ask, it is needed for security, or the law requires it.
          Unlinking Google in Settings, Security, or deleting your account revokes Strata’s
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
          Notifications travel through your browser’s push service, run by Google, Mozilla, Apple or
          Microsoft, or through Google’s for the Android app. Their content is encrypted, so the push
          service cannot read it.
        </p>
        <p className="m-0 text-muted">
          A YouTube video in a page loads from YouTube’s no-cookie address, so YouTube receives your
          network address. An event’s location links to OpenStreetMap, which is contacted only if you
          follow the link. The Android app asks GitHub for new versions and downloads updates from it.
        </p>
        <p className="m-0 text-muted">
          When error reporting is switched on, an unexpected server error sends a report to Sentry
          with the error, the address that failed without its query string, the request headers
          without cookies or sign-in tokens, a request id and your account’s internal id. It never
          includes your email address, what you sent or anything you have written.
        </p>
      </Section>
      <Section level={level} title="Your control">
        <p className="m-0 text-muted">
          In Settings, Your data, you can download your account details as a JSON file. It holds
          nothing else. To keep a copy of other things, export transactions as a CSV file from
          Spending, a page as Markdown or a board as an image from its menu, download your files from
          Files, and follow your events in another calendar with a private calendar link from Agenda,
          Calendars. There is no single export of everything, and tasks and bookmarks have none.
        </p>
        <p className="m-0 text-muted">
          Deleting your account removes the account, your own items and files, and the spaces only you
          belong to, from the database straight away, apart from the deletion note above, and from
          backups as they rotate out. What you added to a space other people belong to stays there.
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
