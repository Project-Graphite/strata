import { aaib } from './aaib';
import { adib } from './adib';
import { alexBank } from './alex-bank';
import { aman } from './aman';
import { banqueDuCaire } from './banque-du-caire';
import { banqueMisr } from './banque-misr';
import { cib } from './cib';
import { emiratesNbd } from './emirates-nbd';
import { etisalatCash } from './etisalat-cash';
import { fawry } from './fawry';
import { hsbc } from './hsbc';
import { instapay } from './instapay';
import { khazna } from './khazna';
import { nbe } from './nbe';
import { nsave } from './nsave';
import { orangeCash } from './orange-cash';
import { paypal } from './paypal';
import { payoneer } from './payoneer';
import { qnb } from './qnb';
import { sympl } from './sympl';
import { telda } from './telda';
import { Institution } from './template';
import { valu } from './valu';
import { vodafoneCash } from './vodafone-cash';
import { wePay } from './we-pay';

export const institutions: Institution[] = [
  cib,
  nbe,
  banqueMisr,
  qnb,
  adib,
  hsbc,
  aaib,
  banqueDuCaire,
  alexBank,
  emiratesNbd,
  vodafoneCash,
  etisalatCash,
  orangeCash,
  wePay,
  fawry,
  aman,
  instapay,
  nsave,
  paypal,
  payoneer,
  telda,
  valu,
  sympl,
  khazna,
];

const international = new Set([nsave, paypal, payoneer]);

export const bankRegions: Record<string, ReadonlySet<Institution>> = {
  EG: new Set(institutions.filter((institution) => !international.has(institution))),
};

export const institutionsIn = (regions: string[]) =>
  institutions.filter((institution) => international.has(institution) || regions.some((region) => bankRegions[region]?.has(institution)));

