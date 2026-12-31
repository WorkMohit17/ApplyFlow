import { useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";

function formatMonthYear(dateStr) {
  if (!dateStr) return "";
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleDateString("en-US", { month: "short", year: "numeric" });
}

function formatYear(dateStr) {
  if (!dateStr) return "";
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return "";
  return String(date.getFullYear());
}

export default function MyProfileTab({ resumeId, onGoToSettings }) {
  const [profile, setProfile] = useState(null);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");

  useEffect(() => {
    if (!resumeId) {
      setProfile(null);
      return undefined;
    }

    let cancelled = false;
    setIsLoading(true);
    setErrorMsg("");

    apiFetch(API_ENDPOINTS.PROFILES.BY_RESUME(resumeId), { method: "GET" })
      .then(async (res) => {
        const body = await res.json().catch(() => null);
        if (cancelled) return;
        if (!res.ok) {
          setErrorMsg(
            body?.error?.message || "Unable to load profile for this resume."
          );
          return;
        }
        setProfile(body?.data || null);
      })
      .catch(() => {
        if (!cancelled) {
          setErrorMsg("Could not connect to the server to load profile.");
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [resumeId]);

  if (!resumeId) {
    return (
      <div className="dash-empty">
        <p className="dash-empty-title">No Active Profile Selected</p>
        <p className="dash-empty-sub">
          Select a resume profile in Settings to view your structured resume.
        </p>
        <button
          type="button"
          className="btn-primary-sm"
          onClick={onGoToSettings}
        >
          Go to Settings
        </button>
      </div>
    );
  }

  if (isLoading) {
    return (
      <div className="dash-empty">
        <div className="status-spinner status-spinner--sm" aria-hidden="true" />
        <p className="dash-empty-sub">Loading your profile...</p>
      </div>
    );
  }

  if (errorMsg) {
    return (
      <div className="dash-empty">
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      </div>
    );
  }

  if (!profile) return null;

  const experiences = profile.experiences || [];
  const projects = profile.projects || [];
  const educations = profile.educations || [];
  const skills = profile.skills || [];
  const certifications = profile.certifications || [];

  return (
    <div className="resume-sheet">
      <header className="resume-header">
        <div className="resume-header-top">
          <div>
            <h2 className="resume-name">{profile.fullName}</h2>
            {profile.headline && (
              <p className="resume-headline">{profile.headline}</p>
            )}
          </div>
          <div className="resume-badges">
            {typeof profile.completenessScore === "number" && (
              <span className="resume-score-badge">
                {profile.completenessScore}% Complete
              </span>
            )}
            {typeof profile.totalExperienceMonths === "number" && (
              <span className="resume-exp-badge">
                {profile.totalExperienceMonths} mos exp
              </span>
            )}
            {onGoToSettings && (
              <button
                type="button"
                className="btn-view-resume"
                onClick={onGoToSettings}
              >
                Switch / Upload Resume
              </button>
            )}
          </div>
        </div>

        <div className="resume-contact-row">
          {profile.email && <span>{profile.email}</span>}
          {profile.phoneNumber && <span>{profile.phoneNumber}</span>}
          {profile.location && <span>{profile.location}</span>}
        </div>
      </header>

      {profile.summary && (
        <section className="resume-section">
          <h3 className="resume-section-title">Summary</h3>
          <p className="resume-summary">{profile.summary}</p>
        </section>
      )}

      {experiences.length > 0 && (
        <section className="resume-section">
          <h3 className="resume-section-title">Experience</h3>
          <div className="resume-entries">
            {experiences.map((exp) => {
              const start = formatMonthYear(exp.startDate);
              const end = exp.isCurrent
                ? "Present"
                : formatMonthYear(exp.endDate);
              const bullets = (exp.description || "")
                .split("\n")
                .map((line) => line.replace(/^[•\-]\s*/, "").trim())
                .filter(Boolean);

              return (
                <article key={exp.id} className="resume-entry">
                  <div className="resume-entry-head">
                    <div>
                      <h4 className="resume-entry-title">{exp.jobTitle}</h4>
                      <p className="resume-entry-sub">
                        {exp.companyName}
                        {exp.employmentType ? ` • ${exp.employmentType}` : ""}
                        {exp.location ? ` • ${exp.location}` : ""}
                      </p>
                    </div>
                    {(start || end) && (
                      <span className="resume-entry-date">
                        {start}
                        {start && end ? " – " : ""}
                        {end}
                      </span>
                    )}
                  </div>
                  {bullets.length > 0 && (
                    <ul className="resume-bullets">
                      {bullets.map((b, idx) => (
                        <li key={idx}>{b}</li>
                      ))}
                    </ul>
                  )}
                </article>
              );
            })}
          </div>
        </section>
      )}

      {projects.length > 0 && (
        <section className="resume-section">
          <h3 className="resume-section-title">Projects</h3>
          <div className="resume-entries">
            {projects.map((proj) => (
              <article key={proj.id} className="resume-entry">
                <div className="resume-entry-head">
                  <div>
                    <h4 className="resume-entry-title">
                      {proj.name}
                      {proj.projectUrl && (
                        <a
                          href={proj.projectUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="resume-proj-link"
                        >
                          GitHub ↗
                        </a>
                      )}
                    </h4>
                  </div>
                </div>
                {proj.techStack?.length > 0 && (
                  <div className="resume-tech-row">
                    {proj.techStack.map((tech, idx) => (
                      <span key={idx} className="resume-tech-pill">
                        {tech}
                      </span>
                    ))}
                  </div>
                )}
                {proj.extractedBullets?.length > 0 && (
                  <ul className="resume-bullets">
                    {proj.extractedBullets.map((b, idx) => (
                      <li key={idx}>{b}</li>
                    ))}
                  </ul>
                )}
              </article>
            ))}
          </div>
        </section>
      )}

      {educations.length > 0 && (
        <section className="resume-section">
          <h3 className="resume-section-title">Education</h3>
          <div className="resume-entries">
            {educations.map((edu) => {
              const startYr = formatYear(edu.startYear);
              const endYr = formatYear(edu.endYear);
              return (
                <article key={edu.id} className="resume-entry">
                  <div className="resume-entry-head">
                    <div>
                      <h4 className="resume-entry-title">
                        {edu.degree}
                        {edu.field ? ` in ${edu.field}` : ""}
                      </h4>
                      <p className="resume-entry-sub">{edu.institution}</p>
                    </div>
                    {(startYr || endYr) && (
                      <span className="resume-entry-date">
                        {startYr}
                        {startYr && endYr ? " – " : ""}
                        {endYr}
                      </span>
                    )}
                  </div>
                </article>
              );
            })}
          </div>
        </section>
      )}

      {skills.length > 0 && (
        <section className="resume-section">
          <h3 className="resume-section-title">Skills ({skills.length})</h3>
          <div className="resume-skills-grid">
            {skills.map((skill) => (
              <span key={skill.id} className="resume-skill-pill">
                {skill.skillName}
              </span>
            ))}
          </div>
        </section>
      )}

      {certifications.length > 0 && (
        <section className="resume-section">
          <h3 className="resume-section-title">Certifications</h3>
          <ul className="resume-bullets">
            {certifications.map((cert, idx) => (
              <li key={cert.id || idx}>{cert.name || String(cert)}</li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
