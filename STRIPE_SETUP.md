# Stripe Integration Setup Guide

This guide explains how to set up the Stripe subscription integration for the Reality Scraper application.

## Overview

The application now includes a subscription system with the following features:
- **24-hour free trial** that starts when users verify their email and set preferences
- **Monthly subscription** (€20/month ~500 CZK)
- **Yearly subscription** (€200/year ~5000 CZK, saves 2 months)
- **Premium features**: Hourly apartment monitoring, email notifications, dashboard access

## Stripe Configuration

### 1. Create Stripe Account
1. Go to [Stripe Dashboard](https://dashboard.stripe.com)
2. Create an account or sign in
3. Switch to **Test mode** for development

### 2. Create Products and Prices
Create two products in your Stripe dashboard:

#### Monthly Subscription
1. Go to Products → Add product
2. Name: "Apartment Monitoring - Monthly"
3. Description: "Monthly subscription for apartment monitoring service"
4. Pricing: €20.00 EUR, recurring monthly
5. Copy the **Price ID** (starts with `price_`)

#### Yearly Subscription  
1. Go to Products → Add product
2. Name: "Apartment Monitoring - Yearly"
3. Description: "Yearly subscription for apartment monitoring service"
4. Pricing: €200.00 EUR, recurring yearly
5. Copy the **Price ID** (starts with `price_`)

### 3. Get API Keys
1. Go to Developers → API keys
2. Copy your **Secret key** (starts with `sk_test_` for test mode)
3. Copy your **Publishable key** (starts with `pk_test_` for test mode)

### 4. Set up Webhook Endpoint
1. Go to Developers → Webhooks
2. Click "Add endpoint"
3. Endpoint URL: `https://yourdomain.com/webhook/stripe`
4. Select events to listen for:
   - `customer.subscription.created`
   - `customer.subscription.updated`
   - `customer.subscription.deleted`
   - `invoice.payment_succeeded`
   - `invoice.payment_failed`
5. Copy the **Webhook secret** (starts with `whsec_`)

## Environment Variables

Add these environment variables to your application:

```bash
# Stripe Configuration
STRIPE_SECRET_KEY=sk_test_your_secret_key_here
STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret_here
STRIPE_MONTHLY_PRICE_ID=price_your_monthly_price_id
STRIPE_YEARLY_PRICE_ID=price_your_yearly_price_id
```

## Application Configuration

The application is already configured with these properties in `application.properties`:

```properties
# Stripe Configuration
stripe.api.key=${STRIPE_SECRET_KEY:sk_test_your_test_key_here}
stripe.webhook.secret=${STRIPE_WEBHOOK_SECRET:whsec_your_webhook_secret_here}
stripe.price.monthly.id=${STRIPE_MONTHLY_PRICE_ID:price_monthly_test_id}
stripe.price.yearly.id=${STRIPE_YEARLY_PRICE_ID:price_yearly_test_id}
stripe.success.url=${app.base-url}/dashboard?payment=success
stripe.cancel.url=${app.base-url}/dashboard?payment=cancel
```

## Database Schema

The following fields have been added to the `users` table:

```sql
ALTER TABLE users ADD COLUMN stripe_customer_id VARCHAR(255);
ALTER TABLE users ADD COLUMN subscription_status VARCHAR(50) DEFAULT 'NONE';
ALTER TABLE users ADD COLUMN subscription_id VARCHAR(255);
ALTER TABLE users ADD COLUMN trial_end_date TIMESTAMP;
ALTER TABLE users ADD COLUMN subscription_current_period_end TIMESTAMP;
ALTER TABLE users ADD COLUMN subscription_price_id VARCHAR(255);
```

## How It Works

### 1. User Registration Flow
1. User registers and receives email verification
2. User verifies email
3. User sets apartment preferences
4. **24-hour free trial automatically starts**

### 2. Subscription Flow
1. User clicks "Subscribe Monthly" or "Subscribe Yearly" on dashboard
2. Redirected to Stripe Checkout
3. After successful payment, webhook updates user subscription status
4. User gains access to premium features

### 3. Premium Feature Access
Users can access premium features (apartment monitoring) if:
- They have an active subscription (`ACTIVE` status)
- They are in trial period (`TRIAL` status and trial hasn't expired)

### 4. Webhook Events
The application handles these Stripe webhook events:
- `customer.subscription.created` - New subscription created
- `customer.subscription.updated` - Subscription status changed
- `customer.subscription.deleted` - Subscription canceled
- `invoice.payment_succeeded` - Payment successful
- `invoice.payment_failed` - Payment failed

## Testing

### Test with Stripe CLI
1. Install [Stripe CLI](https://stripe.com/docs/stripe-cli)
2. Login: `stripe login`
3. Forward webhooks to local development:
   ```bash
   stripe listen --forward-to localhost:8080/webhook/stripe
   ```
4. Use test card numbers from [Stripe Testing](https://stripe.com/docs/testing)

### Test Cards
- **Successful payment**: `4242424242424242`
- **Payment fails**: `4000000000000002`
- **3D Secure required**: `4000002500003155`

## Subscription Status Enum

The application uses these subscription statuses:
- `NONE` - No subscription
- `TRIAL` - In free trial period
- `ACTIVE` - Active paid subscription
- `PAST_DUE` - Payment failed, subscription past due
- `CANCELED` - Subscription canceled
- `UNPAID` - Subscription unpaid
- `INCOMPLETE` - Subscription incomplete (payment action required)
- `INCOMPLETE_EXPIRED` - Subscription expired during setup

## API Endpoints

### Subscription Management
- `POST /subscription/checkout/monthly` - Create monthly checkout session
- `POST /subscription/checkout/yearly` - Create yearly checkout session
- `POST /subscription/manage` - Access customer portal for subscription management

### Webhooks
- `POST /webhook/stripe` - Stripe webhook endpoint (must be publicly accessible)

## Customer Portal

Users with active subscriptions can access the Stripe Customer Portal to:
- Update payment methods
- Download invoices
- Cancel subscriptions
- View billing history

## Security Considerations

1. **Webhook Signature Verification**: All webhooks are verified using Stripe's signature
2. **Environment Variables**: Never commit API keys to version control
3. **HTTPS Required**: Stripe requires HTTPS for webhook endpoints in production
4. **Rate Limiting**: Consider implementing rate limiting for subscription endpoints

## Production Deployment

1. Switch to Stripe **Live mode**
2. Update environment variables with live API keys
3. Update webhook endpoint URL to production domain
4. Ensure HTTPS is enabled
5. Test the complete flow with real payment methods

## Troubleshooting

### Common Issues
1. **Webhook signature verification fails**: Check webhook secret matches
2. **User not found for Stripe customer**: Ensure customer metadata includes user_id
3. **Payment fails**: Check Stripe logs in dashboard
4. **Trial not starting**: Verify user has email verified and preferences set

### Logs
The application logs all Stripe operations. Check logs for:
- Subscription creation/updates
- Webhook processing
- Payment failures
- Trial activation

## Support

For Stripe-related issues:
1. Check [Stripe Documentation](https://docs.stripe.com)
2. Use [Stripe Dashboard](https://dashboard.stripe.com) logs
3. Test with [Stripe CLI](https://stripe.com/docs/stripe-cli)

For application-specific issues, check the application logs and ensure all environment variables are properly configured. 