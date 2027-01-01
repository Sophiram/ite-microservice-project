export interface Product {
  gallery?: string[];
  recommendedProductIds?: string[];
  id: string;
  businessId: string;
  sku: string;
  name: string;
  description: string;
  unitPrice: number;
  currency: string;
  availableQuantity: number;
  status: "ACTIVE" | "INACTIVE" | "DISCONTINUED" | string;
}

export interface SessionUser {
  sub: string;
  username: string;
  email?: string;
  name?: string;
  roles: string[];
  scopes: string[];
}

export interface CustomerProfile {
  customerId: string;
  username: string;
  familyName: string;
  givenName: string;
  email: string;
  phoneNumber: string;
  status: string;
  segment: string;
}

export interface CartItem {
  product: Product;
  quantity: number;
}

export interface OrderSummary {
  orderId: string;
  totalAmount: number;
  currency: string;
  orderStatus: "PENDING" | "PAID" | "APPROVED" | "CANCELLING" | "CANCELLED" | string;
}

export interface OrderDetail extends OrderSummary {
  trackingId: string;
  customerId: string;
  businessId: string;
  deliveryAddress?: {
    street: string;
    postalCode: string;
    city: string;
  };
  items: {
    productId: string;
    quantity: number;
    price: number;
    subTotal: number;
  }[];
}

export interface PaymentAttempt {
  id: string;
  order_id: string;
  provider: "BAKONG" | "STRIPE";
  amount_minor: number;
  currency: string;
  status: "CREATED" | "PENDING" | "PAID" | "FAILED" | "EXPIRED" | "CANCELLED";
  provider_reference: string | null;
  created_at: string;
  updated_at: string;
  expires_at: string;
  action_required: boolean;
  delivered: boolean;
}

export function deriveCategory(product: Product): string {
  const prefix = (product.sku || "").split("-")[0]?.trim().toUpperCase();
  if (prefix && prefix.length >= 2 && prefix.length <= 16) {
    return prefix;
  }
  return "GENERAL";
}

export function formatMoney(amount: number, currency = "USD"): string {
  return `${currency} ${Number(amount || 0).toFixed(2)}`;
}
