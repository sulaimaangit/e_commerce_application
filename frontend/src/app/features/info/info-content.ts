/**
 * Customer-information pages. EVERY TEXT HERE IS PLACEHOLDER: the business must replace it with its real
 * contact details and legally reviewed policies before launch. The pages say so on screen.
 */
export interface InfoSection {
  heading: string;
  paragraphs: string[];
}
export interface InfoPage {
  title: string;
  eyebrow: string;
  intro: string;
  sections: InfoSection[];
}

export const INFO_PAGES: Record<string, InfoPage> = {
  contact: {
    title: 'Contact us',
    eyebrow: 'Help',
    intro: 'Questions about a part, an order or a delivery? Reach the RigForge team using the details below.',
    sections: [
      {
        heading: 'Customer support',
        paragraphs: [
          'Email: [support email address to be added]',
          'Phone: [support phone number to be added]',
          'Hours: [support hours to be added, e.g. Monday to Saturday, 10:00 to 19:00 IST]',
        ],
      },
      {
        heading: 'Order questions',
        paragraphs: [
          'Signed-in customers can follow every order from Your orders. Please include your order number when you write to us.',
        ],
      },
      {
        heading: 'Registered business address',
        paragraphs: ['[Registered company name, address and GSTIN to be added]'],
      },
    ],
  },
  shipping: {
    title: 'Shipping policy',
    eyebrow: 'Help',
    intro: 'How and when RigForge orders are packed and delivered within India.',
    sections: [
      {
        heading: 'Where we deliver',
        paragraphs: ['[Serviceable regions and any PIN codes that are not served to be added]'],
      },
      {
        heading: 'Dispatch and delivery times',
        paragraphs: [
          '[Typical dispatch time after an order is confirmed to be added]',
          '[Typical delivery time by region to be added]',
        ],
      },
      {
        heading: 'Shipping charges',
        paragraphs: ['[Shipping fees and any free-shipping threshold to be added]'],
      },
      {
        heading: 'Tracking',
        paragraphs: [
          'Your order page shows each step, from placed and confirmed to packed, shipped and delivered, and updates on its own.',
        ],
      },
    ],
  },
  returns: {
    title: 'Returns and refunds',
    eyebrow: 'Help',
    intro: 'What to do if a part arrives damaged, is faulty or is not what you ordered.',
    sections: [
      {
        heading: 'Return window',
        paragraphs: ['[Number of days to request a return, and which items are eligible, to be added]'],
      },
      {
        heading: 'Damaged or faulty items',
        paragraphs: ['[How to report damage in transit or a dead-on-arrival part, and what evidence is needed, to be added]'],
      },
      {
        heading: 'Refunds',
        paragraphs: [
          '[How refunds are paid back for card, UPI, net banking and cash-on-delivery orders, and how long they take, to be added]',
        ],
      },
      {
        heading: 'Cancelling an order',
        paragraphs: ['Orders can be cancelled from the order page until they are packed.'],
      },
    ],
  },
  privacy: {
    title: 'Privacy policy',
    eyebrow: 'Legal',
    intro: 'How RigForge collects, uses and protects your personal data.',
    sections: [
      {
        heading: 'What we collect',
        paragraphs: [
          'To run your account and deliver orders the store keeps your name, email address, phone number, delivery addresses and order history.',
          'Card details are entered with the payment provider and are not stored by RigForge.',
        ],
      },
      {
        heading: 'How we use it',
        paragraphs: ['[Purposes, legal basis and retention periods to be added after legal review]'],
      },
      {
        heading: 'Who we share it with',
        paragraphs: ['[Payment, courier and email providers that receive data, to be added]'],
      },
      {
        heading: 'Your rights',
        paragraphs: [
          'You can view and update your profile and addresses from Your account at any time.',
          '[How to request a copy or deletion of your data, and the grievance officer contact, to be added]',
        ],
      },
    ],
  },
  terms: {
    title: 'Terms of use',
    eyebrow: 'Legal',
    intro: 'The terms that apply when you use the RigForge store and place an order.',
    sections: [
      {
        heading: 'Orders and pricing',
        paragraphs: [
          'All prices are shown in Indian rupees. An order is accepted once it is confirmed, which for online payments is when the payment succeeds.',
          '[Rules for pricing errors, stock availability and order limits to be added]',
        ],
      },
      {
        heading: 'Warranty',
        paragraphs: ['[How manufacturer warranties are handled to be added]'],
      },
      {
        heading: 'Liability and governing law',
        paragraphs: ['[Limitation of liability, governing law and jurisdiction to be added after legal review]'],
      },
    ],
  },
};
