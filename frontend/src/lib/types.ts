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
  status: OrgStatus;
  plan?: Plan;
  subscriptionEndsAt?: string;
  operational: boolean;
  daysLeft?: number;
  createdAt: string;
}

export interface User {
  id: string;
  email: string;
  fullName: string;
  phone?: string;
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
  primaryColor: string;
  logoFileId?: string;
  invoiceFooter?: string;
}

export interface Me {
  user: User;
  organization?: OrganizationSummary;
  settings?: OrgSettings;
}

export interface SubscriptionPayment {
  id: string;
  organizationId: string;
  organizationName: string;
  plan: Plan;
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
}

export type UnitStatus = "VACANT" | "OCCUPIED" | "RESERVED" | "MAINTENANCE";

export interface Unit {
  id: string;
  buildingId: string;
  buildingName: string;
  unitNumber: string;
  floor?: number;
  unitType?: string;
  areaSqm?: number;
  bedrooms?: number;
  monthlyRent: number;
  deposit: number;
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
  portalEmail?: string;
}

export type LeaseStatus = "DRAFT" | "ACTIVE" | "EXPIRED" | "TERMINATED";

export interface Lease {
  id: string;
  unitId: string;
  unitNumber: string;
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
  status: LeaseStatus;
  terms?: string;
  invoicedUntil?: string;
  terminatedAt?: string;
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

export type LookupCategory = "UNIT_TYPE" | "EXPENSE_CATEGORY" | "MAINTENANCE_CATEGORY" | "PAYMENT_METHOD" | "ID_TYPE";

export interface Lookup {
  id: string;
  category: LookupCategory;
  code: string;
  label: string;
  active: boolean;
  sortOrder: number;
}
