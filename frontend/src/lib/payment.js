// Taking the payment. With Razorpay (test mode) the browser opens Razorpay Checkout; the server then checks the
// signature. Without Razorpay keys the API uses its simulated gateway and the page shows a demo payment dialog.
const CHECKOUT_SCRIPT = 'https://checkout.razorpay.com/v1/checkout.js';

let scriptPromise = null;

function loadCheckout() {
  if (window.Razorpay) return Promise.resolve();
  scriptPromise ??= new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = CHECKOUT_SCRIPT;
    script.async = true;
    script.onload = () => resolve();
    script.onerror = () => {
      scriptPromise = null;
      reject(new Error('Could not load Razorpay Checkout. Check your connection and try again.'));
    };
    document.body.appendChild(script);
  });
  return scriptPromise;
}

/**
 * Opens Razorpay Checkout for a payment order. Resolves with { orderId, paymentId, signature } when the guest paid,
 * resolves null when they closed the window, rejects when the payment failed.
 */
export async function payWithRazorpay(payment, booking) {
  await loadCheckout();
  return new Promise((resolve, reject) => {
    const checkout = new window.Razorpay({
      key: payment.keyId,
      order_id: payment.orderId,
      amount: payment.amountPaise,
      currency: payment.currency,
      name: 'SeatLock',
      description: `${booking.showTitle} · ${booking.seats.join(', ')}`,
      prefill: { name: booking.customerName, email: booking.customerEmail, contact: booking.customerPhone },
      notes: { booking_reference: booking.reference },
      theme: { color: '#7c3aed' },
      handler: (response) =>
        resolve({
          orderId: response.razorpay_order_id,
          paymentId: response.razorpay_payment_id,
          signature: response.razorpay_signature,
        }),
      modal: { ondismiss: () => resolve(null) },
    });
    checkout.on('payment.failed', (response) =>
      reject(new Error(response?.error?.description || 'The payment failed. You can try again.')),
    );
    checkout.open();
  });
}
