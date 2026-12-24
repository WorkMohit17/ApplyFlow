import { useEffect, useState } from "react";

const STEPS = [
  {
    id: "resume",
    title: "1. Upload Your Resume",
    description:
      "Upload your resume and let ApplyFlow automatically extract your skills, experience, education, and professional details.",
    accentClass: "step-slide--resume",
    icon: (
      <svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
        <rect width="48" height="48" rx="12" fill="#EFF6FF" />
        <rect
          x="13"
          y="10"
          width="18"
          height="24"
          rx="3"
          fill="#FFFFFF"
          stroke="#93C5FD"
          strokeWidth="1.6"
        />
        <path
          d="M17 17H27M17 21.5H27M17 26H23"
          stroke="#2563EB"
          strokeWidth="1.8"
          strokeLinecap="round"
        />
        <circle cx="33" cy="32" r="7" fill="#2563EB" />
        <path
          d="M33 35V29M33 29L30.5 31.5M33 29L35.5 31.5"
          stroke="#FFFFFF"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    ),
  },
  {
    id: "save",
    title: "2. Save Jobs Anywhere",
    description:
      "Browse job portals and save interesting opportunities directly to ApplyFlow with a right-click.",
    accentClass: "step-slide--save",
    icon: (
      <svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
        <rect width="48" height="48" rx="12" fill="#FFF7ED" />
        <rect
          x="10"
          y="12"
          width="24"
          height="20"
          rx="3.5"
          fill="#FFFFFF"
          stroke="#FDBA74"
          strokeWidth="1.6"
        />
        <path d="M10 17.5H34" stroke="#FED7AA" strokeWidth="1.5" />
        <path
          d="M15 22.5H24M15 26.5H21"
          stroke="#EA580C"
          strokeWidth="1.8"
          strokeLinecap="round"
        />
        <circle cx="33" cy="32" r="7" fill="#EA580C" />
        <path
          d="M30.5 28.8C30.5 28.3582 30.8582 28 31.3 28H34.7C35.1418 28 35.5 28.3582 35.5 28.8V35.5L33 33.7L30.5 35.5V28.8Z"
          fill="#FFFFFF"
        />
      </svg>
    ),
  },
  {
    id: "analyze",
    title: "3. Analyze & Track",
    description:
      "Compare jobs with your resume, discover missing skills, and keep track of your applications.",
    accentClass: "step-slide--analyze",
    icon: (
      <svg viewBox="0 0 48 48" fill="none" xmlns="http://www.w3.org/2000/svg">
        <rect width="48" height="48" rx="12" fill="#ECFDF5" />
        <circle
          cx="22"
          cy="23"
          r="10"
          fill="#FFFFFF"
          stroke="#A7F3D0"
          strokeWidth="2.5"
        />
        <path
          d="M22 13C27.5228 13 32 17.4772 32 23C32 28.5228 27.5228 33 22 33C18.5 33 15.4 31.2 13.6 28.5"
          stroke="#059669"
          strokeWidth="2.5"
          strokeLinecap="round"
        />
        <path
          d="M18.5 23.2L21 25.7L26 20.7"
          stroke="#059669"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx="33" cy="32" r="7" fill="#059669" />
        <path
          d="M29.5 34L32 31.5L33.8 33.2L36.5 30"
          stroke="#FFFFFF"
          strokeWidth="1.8"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    ),
  },
];

export default function StepCarousel() {
  const [activeIndex, setActiveIndex] = useState(0);
  useEffect(() => {
    const timer = window.setInterval(() => {
      setActiveIndex((prev) => (prev + 1) % STEPS.length);
    }, 2000);

    return () => window.clearInterval(timer);
  }, []);

  return (
    <section className="steps-section" aria-labelledby="steps-heading">
      <h2 id="steps-heading" className="section-heading">
        Get started in 3 simple steps
      </h2>

      <div className="carousel-viewport" aria-roledescription="carousel">
        <div
          className="carousel-track"
          style={{ transform: `translateX(-${activeIndex * 100}%)` }}
        >
          {STEPS.map((step) => (
            <article
              key={step.id}
              className={`step-slide ${step.accentClass}`}
              aria-label={step.title}
            >
              <div className="step-icon" aria-hidden="true">
                {step.icon}
              </div>
              <div className="step-content">
                <h3 className="step-title">{step.title}</h3>
                <p className="step-description">{step.description}</p>
              </div>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
}
