export type Role = "SUPER_ADMIN" | "OWNER" | "MANAGER" | "ACCOUNTANT" | "MAINTENANCE" | "RENTER";
export type OrgStatus = "PENDING_PAYMENT" | "PENDING_APPROVAL" | "ACTIVE" | "EXPIRED" | "SUSPENDED";

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export interface Plan {
  id: string;
  name: string;
  description?: string;
  monthlyPrice: number;
  currency: string;
  maxBuildings?: number;
  maxUnits?: number;
  maxUsers?: number;
  extraBuildingFee?: number;
  features?: string;
  active: boolean;
  sortOrder: number;
}

export interface OrganizationSummary {
  id: string;
  name: string;
  slug: string;
  email: string;
  phone?: string;
  address?: string;
  tin?: string;
  status: OrgStatus;
  plan?: Plan;
  subscriptionEndsAt?: string;
  operational: boolean;
  daysLeft?: number;
  currency: string;
  monthlyFee: number;
  includedBuildings?: number;
  extraBuildingFee: number;
  licensedBuildings?: number;
  billingPeriodMonths: number;
  monthlyCharge: number;
  periodCharge: number;
  contractSignedOn?: string;
  createdAt: string;
  specialTerms?: string;
  trialEndsOn?: string;
}

export interface PaymentAccount {
  type: "BANK" | "MOBILE_MONEY";
  provider: string;
  accountName?: string;
  accountNumber: string;
  note?: string;
}

export interface User {
  id: string;
  email?: string;
  fullName: string;
  phone: string;
  role: Role;
  orgId?: string;
  renterId?: string;
  active: boolean;
  lastLoginAt?: string;
  createdAt: string;
}

export interface OrgSettings {
  currency: string;
  taxRate: number;
  invoicePrefix: string;
  nextInvoiceNumber: number;
  receiptPrefix: string;
  paymentDueDays: number;
  graceDays: number;
  lateFeeType: "NONE" | "FIXED" | "PERCENT";
  lateFeeValue: number;
  autoGenerateInvoices: boolean;
  leaseExpiryAlertDays: number;
  logoFileId?: string;
  invoiceFooter?: string;
  invoiceLeadDays: number;
  remindersEnabled: boolean;
  reminderDaysBefore: string;
  overdueReminderDays: string;
  reminderEmailSubject: string;
  reminderEmailTemplate: string;
  overdueEmailSubject: string;
  overdueEmailTemplate: string;
  leaseAgreementTemplate: string;
  alertsEnabled: boolean;
  alertDaysBefore: number;
  alertOverdue: boolean;
  alertLeaseEnding: boolean;
  emailOwnerAlerts: boolean;
  leaseEndingEmailSubject: string;
  leaseEndingEmailTemplate: string;
  agreementPrefix: string;
  nextAgreementNumber: number;
  defaultLeaseMonths: number;
  defaultInitialMonths: number;
}

export interface Me {
  user: User;
  organization?: OrganizationSummary;
  settings?: OrgSettings;
}

export type PaymentKind = "SUBSCRIPTION" | "EXTRA_BUILDINGS";

export interface SubscriptionPayment {
  id: string;
  organizationId: string;
  organizationName: string;
  plan: Plan;
  kind: PaymentKind;
  extraBuildings: number;
  recordedByAdmin: boolean;
  months: number;
  amount: number;
  currency: string;
  transactionId: string;
  paymentMethod: string;
  payerName?: string;
  paymentDate?: string;
  note?: string;
  receiptFileId?: string;
  receiptFileName?: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  reviewNote?: string;
  reviewedAt?: string;
  periodStart?: string;
  periodEnd?: string;
  createdAt: string;
}

export interface Building {
  id: string;
  name: string;
  code?: string;
  address?: string;
  city?: string;
  floors?: number;
  description?: string;
  active: boolean;
  totalUnits: number;
  occupiedUnits: number;
  floorCount: number;
}

export interface Floor {
  id: string;
  buildingId: string;
  buildingName: string;
  floorNumber: number;
  name: string;
  description?: string;
  units: number;
  occupied: number;
}

export type UnitKind = "UNIT" | "WHOLE_FLOOR" | "EVENT_SPACE";
export type EventPriceUnit = "EVENT" | "DAY" | "HALF_DAY" | "HOUR";

export type UnitStatus = "VACANT" | "OCCUPIED" | "RESERVED" | "MAINTENANCE";

export interface Unit {
  id: string;
  buildingId: string;
  buildingName: string;
  floorId: string;
  floor?: number;
  floorName?: string;
  unitNumber: string;
  kind: UnitKind;
  unitType?: string;
  areaSqm?: number;
  bedrooms?: number;
  monthlyRent?: number;
  deposit?: number;
  eventPrice?: number;
  eventPriceUnit?: EventPriceUnit;
  capacity?: number;
  status: UnitStatus;
  description?: string;
}

export interface Renter {
  id: string;
  renterType: "INDIVIDUAL" | "COMPANY";
  fullName: string;
  phone: string;
  email?: string;
  idType?: string;
  idNumber?: string;
  tin?: string;
  address?: string;
  emergencyContact?: string;
  notes?: string;
  activeLeases: number;
  hasPortalAccount: boolean;
  portalPhone?: string;
}

export type LeaseStatus = "DRAFT" | "ACTIVE" | "EXPIRED" | "TERMINATED";

export interface Lease {
  id: string;
  unitId: string;
  unitNumber: string;
  unitKind: UnitKind;
  floorName?: string;
  buildingId: string;
  buildingName: string;
  renterId: string;
  renterName: string;
  renterPhone: string;
  startDate: string;
  endDate: string;
  monthlyRent: number;
  deposit: number;
  billingCycleMonths: number;
  initialMonths?: number;
  collectDeposit: boolean;
  agreementNumber?: string;
  signedOn?: string;
  status: LeaseStatus;
  terms?: string;
  invoicedUntil?: string;
  terminatedAt?: string;
  nextPaymentDate?: string;
}

export interface Agreement {
  leaseId: string;
  agreementNumber?: string;
  title: string;
  body: string;
  signedOn?: string;
  organizationName: string;
  renterName: string;
}

export interface RentalQuote {
  monthlyRent: number;
  initialMonths: number;
  initialRent: number;
  initialTax: number;
  deposit: number;
  totalAtSigning: number;
  startDate: string;
  endDate: string;
  paidUntil: string;
  nextPaymentDate?: string;
  billingCycleMonths: number;
  nextPaymentAmount: number;
  taxRate: number;
  currency: string;
}

export interface RentalResponse {
  lease: Lease;
  quote: RentalQuote;
  invoices: { id: string; invoiceNumber: string; total: number; balance: number; dueDate: string }[];
  payments: { id: string; receiptNumber: string; amount: number; invoiceNumber: string }[];
  balanceDue: number;
}

export type BookingStatus = "CONFIRMED" | "COMPLETED" | "CANCELLED";

export interface Booking {
  id: string;
  unitId: string;
  spaceName: string;
  floorName?: string;
  buildingId: string;
  buildingName: string;
  renterId?: string;
  customerName: string;
  customerPhone: string;
  eventType?: string;
  title: string;
  eventDate: string;
  endDate?: string;
  startTime?: string;
  endTime?: string;
  guests?: number;
  listPrice: number;
  price: number;
  status: BookingStatus;
  notes?: string;
  invoiceId?: string;
  invoiceNumber?: string;
  invoiceStatus?: InvoiceStatus;
  paid: number;
  balance: number;
  createdAt: string;
}

export type CollectionStatus = "PAID" | "PARTIAL" | "UNPAID" | "OVERDUE" | "NOT_INVOICED";

export interface CollectionRow {
  leaseId: string;
  renterId: string;
  renter: string;
  phone: string;
  building: string;
  unit: string;
  floor?: string;
  monthlyRent: number;
  dueForMonth: number;
  paidInMonth: number;
  balance: number;
  paidUntil?: string;
  invoices: string[];
  status: CollectionStatus;
}

export interface CollectionReport {
  month: string;
  buildingId?: string;
  rows: CollectionRow[];
  counts: Partial<Record<CollectionStatus, number>>;
  totalDue: number;
  totalPaidInMonth: number;
  totalBalance: number;
}

export interface Contract {
  id: string;
  organizationId: string;
  organizationName: string;
  contractNumber: string;
  planName?: string;
  monthlyFee: number;
  currency: string;
  includedBuildings?: number;
  extraBuildingFee: number;
  licensedBuildings?: number;
  billingPeriodMonths: number;
  startDate?: string;
  title: string;
  body: string;
  status: "DRAFT" | "SIGNED" | "SUPERSEDED";
  ownerSignatory?: string;
  platformSignatory?: string;
  signedOn?: string;
  acceptedOnline: boolean;
  createdAt: string;
  sharedAt?: string;
  specialTerms?: string;
  monthlyCharge: number;
  periodAmount: number;
}

export interface Notification {
  id: string;
  orgId?: string;
  channel: "EMAIL" | "SMS";
  recipient: string;
  subject?: string;
  body: string;
  kind: string;
  refId?: string;
  status: "SENT" | "LOGGED" | "FAILED";
  error?: string;
  sentAt?: string;
  createdAt: string;
}

export interface SubscriptionOverview {
  organization: OrganizationSummary;
  plans: Plan[];
  payments: SubscriptionPayment[];
  hasPendingPayment: boolean;
  buildingsUsed: number;
  remainingMonths: number;
  paymentOptions: { instructions: string; methods: string[]; allowedMonths: number[]; warningDays: number; accounts: PaymentAccount[]; monthlyCharge: number; periodAmount: number };
}

export interface OrganizationDetail {
  organization: OrganizationSummary;
  owner?: User;
  payments: SubscriptionPayment[];
  buildingsUsed: number;
  unitsUsed: number;
  contracts: Contract[];
}

export type InvoiceStatus = "ISSUED" | "PARTIALLY_PAID" | "PAID" | "OVERDUE" | "VOID";

export interface RentPayment {
  id: string;
  receiptNumber: string;
  invoiceId: string;
  invoiceNumber: string;
  renterId: string;
  renterName: string;
  amount: number;
  method: string;
  reference?: string;
  paidOn: string;
  notes?: string;
}

export interface Invoice {
  id: string;
  invoiceNumber: string;
  renterId: string;
  renterName: string;
  renterPhone: string;
  leaseId?: string;
  unitNumber?: string;
  buildingName?: string;
  periodStart?: string;
  periodEnd?: string;
  issueDate: string;
  dueDate: string;
  subtotal: number;
  taxAmount: number;
  lateFee: number;
  total: number;
  paidAmount: number;
  balance: number;
  status: InvoiceStatus;
  notes?: string;
  items: { description: string; amount: number }[];
  payments?: RentPayment[];
}

export interface MaintenanceRequest {
  id: string;
  unitId: string;
  unitNumber: string;
  buildingName: string;
  renterId?: string;
  renterName?: string;
  title: string;
  description?: string;
  category?: string;
  priority: "LOW" | "MEDIUM" | "HIGH" | "URGENT";
  status: "OPEN" | "IN_PROGRESS" | "RESOLVED" | "CLOSED" | "CANCELLED";
  assignedToId?: string;
  assignedToName?: string;
  cost?: number;
  resolution?: string;
  resolvedAt?: string;
  createdAt: string;
}

export interface Expense {
  id: string;
  buildingId?: string;
  buildingName?: string;
  category: string;
  amount: number;
  expenseDate: string;
  vendor?: string;
  description?: string;
  receiptFileId?: string;
}

export type LookupCategory = "UNIT_TYPE" | "EXPENSE_CATEGORY" | "MAINTENANCE_CATEGORY" | "PAYMENT_METHOD" | "ID_TYPE" | "EVENT_TYPE";

export interface Lookup {
  id: string;
  category: LookupCategory;
  code: string;
  label: string;
  active: boolean;
  sortOrder: number;
}

export type AlertType = "RENT_DUE" | "RENT_OVERDUE" | "LEASE_ENDING";
export type AlertStatus = "NEW" | "READ" | "EMAILED" | "DISMISSED" | "RESOLVED";

/** Something for the owner to act on: email the renter or leave it. */
export interface OwnerAlert {
  id: string;
  type: AlertType;
  status: AlertStatus;
  open: boolean;
  title: string;
  message: string;
  renterId?: string;
  renterName?: string;
  renterEmail?: string;
  renterPhone?: string;
  leaseId?: string;
  space?: string;
  buildingName?: string;
  invoiceId?: string;
  invoiceNumber?: string;
  dueDate?: string;
  daysLeft?: number;
  amount?: number;
  currency: string;
  createdAt: string;
  readAt?: string;
  actedAt?: string;
  actedByName?: string;
  emailedTo?: string;
}

export interface AlertSummary { open: number; unread: number; rentDue: number; overdue: number; leaseEnding: number }

export interface EmailDraft { to?: string; subject: string; body: string; emailEnabled: boolean }
