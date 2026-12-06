import "./App.css";

const features = [
  {
    number: "01",
    title: "CIE Assessment",
    description: "Manage internal assessments, student marks and evaluation records in one place.",
    icon: "✦",
  },
  {
    number: "02",
    title: "CO Attainment",
    description: "Measure course outcome achievement with clear and meaningful analysis.",
    icon: "◎",
  },
  {
    number: "03",
    title: "PO & PSO Analysis",
    description: "Understand programme outcomes through organised attainment reports.",
    icon: "◈",
  },
  {
    number: "04",
    title: "Smart Reports",
    description: "Generate academic insights and make better data-driven decisions.",
    icon: "▤",
  },
];

const steps = [
  ["01", "Add Academic Data", "Enter courses, assessments and student marks."],
  ["02", "Evaluate Performance", "Organise CIE marks and assessment results."],
  ["03", "Calculate Attainment", "Analyse CO, PO and PSO attainment."],
  ["04", "Generate Reports", "View results and identify areas for improvement."],
];

function App() {
  return (
    <div className="site">
      <header className="header">
        <a className="brand" href="#home">
          CIE<span>FLOW</span><i>✦</i>
        </a>

        <nav>
          <a href="#home">Home</a>
          <a href="#about">About</a>
          <a href="#features">Features</a>
          <a href="#process">How it works</a>
          <a href="#contact">Contact</a>
        </nav>

        <a href="#login" className="header-btn">Sign in ↗</a>
      </header>

      <main>
        {/* HERO */}
        <section className="hero" id="home">
          <div className="hero-content">
            <div className="eyebrow">
              <span></span> SMART ACADEMIC MANAGEMENT
            </div>

            <h1>
              Every Mark Has
              <br />
              A <em>Meaning.</em>
              <br />
              Every Outcome,
              <br />
              A <em>Future.</em>
            </h1>

            <p>
              A smarter way to manage CIE assessments, measure course
              outcomes and transform academic data into meaningful insights.
            </p>

            <div className="hero-buttons">
              <a href="#features" className="primary-btn">
                Explore Platform <span>↗</span>
              </a>
              <a href="#about" className="text-btn">
                Discover more ↓
              </a>
            </div>

            <div className="hero-stats">
              <div>
                <strong>01</strong>
                <span>ASSESSMENTS</span>
              </div>
              <div>
                <strong>02</strong>
                <span>ATTAINMENT</span>
              </div>
              <div>
                <strong>03</strong>
                <span>REPORTS</span>
              </div>
            </div>
          </div>

          <div className="hero-visual">
            <div className="image-frame">
              <img
                src="https://images.unsplash.com/photo-1434030216411-0b793f4b4173?w=1000"
                alt="Student working on academic planning"
              />
              <div className="image-label">
                <span>✦</span>
                <div>
                  <strong>Academic Excellence</strong>
                  <small>Powered by meaningful insights</small>
                </div>
              </div>
            </div>

            <div className="floating-card floating-one">
              <span>↗</span>
              <div>
                <strong>Smart Analysis</strong>
                <small>Better decisions</small>
              </div>
            </div>

            <div className="floating-card floating-two">
              <span>✦</span>
              <div>
                <strong>CO Attainment</strong>
                <small>Track performance</small>
              </div>
            </div>

            <div className="hero-orbit"></div>
          </div>
        </section>

        {/* ABOUT */}
        <section className="about-section section-space" id="about">
          <div className="section-heading">
            <span className="section-tag">01 — ABOUT THE PLATFORM</span>
            <h2>
              Turning academic
              <br />
              information into <em>insight.</em>
            </h2>
          </div>

          <div className="about-grid">
            <div className="about-image">
              <img
                src="https://images.unsplash.com/photo-1524178232363-1fb2b075b655?w=1000"
                alt="Students learning in a classroom"
              />
              <div className="image-caption">
                <strong>Learn. Evaluate. Improve.</strong>
                <span>One connected academic workspace.</span>
              </div>
            </div>

            <div className="about-content">
              <div className="about-symbol">✳</div>
              <h3>More than just academic records.</h3>
              <p>
                CIEFLOW is designed to simplify academic assessment and
                outcome measurement. It brings important academic activities
                together in one organised platform.
              </p>
              <p>
                From recording internal assessment marks to understanding
                course outcome attainment, the platform helps faculty and
                academic administrators work with clarity.
              </p>
              <a href="#process" className="under-link">
                See how it works <span>↗</span>
              </a>
            </div>
          </div>
        </section>

        {/* FEATURES */}
        <section className="features-section section-space" id="features">
          <div className="section-heading centered">
            <span className="section-tag">02 — WHAT WE OFFER</span>
            <h2>
              Everything you need.
              <br />
              <em>One intelligent platform.</em>
            </h2>
            <p>
              Purposeful tools to simplify academic evaluation and analysis.
            </p>
          </div>

          <div className="feature-grid">
            {features.map((feature) => (
              <article className="feature-card" key={feature.number}>
                <div className="feature-top">
                  <span>{feature.number}</span>
                  <div className="feature-icon">{feature.icon}</div>
                </div>
                <h3>{feature.title}</h3>
                <p>{feature.description}</p>
                <a href="#login">Explore feature ↗</a>
              </article>
            ))}
          </div>

          <div className="feature-banner">
            <div>
              <span className="section-tag">A BETTER WAY TO EVALUATE</span>
              <h3>Make academic progress visible.</h3>
              <p>
                Organised data. Clear analysis. Meaningful improvement.
              </p>
            </div>
            <img
              src="https://images.unsplash.com/photo-1454165804606-c3d57bc86b40?w=800"
              alt="Academic data and planning"
            />
          </div>
        </section>

        {/* PROCESS */}
        <section className="process-section section-space" id="process">
          <div className="section-heading">
            <span className="section-tag">03 — SIMPLE WORKFLOW</span>
            <h2>
              Four steps.
              <br />
              <em>One smarter journey.</em>
            </h2>
          </div>

          <div className="process-grid">
            {steps.map((step) => (
              <div className="process-card" key={step[0]}>
                <span className="process-number">{step[0]}</span>
                <div className="process-line"></div>
                <h3>{step[1]}</h3>
                <p>{step[2]}</p>
              </div>
            ))}
          </div>
        </section>

        {/* DASHBOARD PREVIEW */}
        <section className="dashboard-section section-space" id="outcomes">
          <div className="dashboard-intro">
            <span className="section-tag">04 — ACADEMIC INSIGHTS</span>
            <h2>
              See the bigger
              <br />
              <em>academic picture.</em>
            </h2>
            <p>
              Bring assessment records and attainment information together
              to understand academic performance.
            </p>
            <a href="#login" className="primary-btn">
              Enter Workspace ↗
            </a>
          </div>

          <div className="dashboard-card">
            <div className="dashboard-header">
              <div>
                <small>ACADEMIC OVERVIEW</small>
                <h3>Performance Dashboard</h3>
              </div>
              <span className="dashboard-dot">● LIVE PREVIEW</span>
            </div>

            <div className="dashboard-metrics">
              <div>
                <small>ASSESSMENTS</small>
                <strong> CIE </strong>
                <span>Evaluation records</span>
              </div>
              <div>
                <small>OUTCOMES</small>
                <strong> CO </strong>
                <span>Course attainment</span>
              </div>
              <div>
                <small>REPORTS</small>
                <strong> PDF </strong>
                <span>Academic insights</span>
              </div>
            </div>

            <div className="chart-area">
              <div className="chart-title">
                <strong>Illustrative Performance View</strong>
                <span>Sample data</span>
              </div>
              <div className="chart-bars">
                {[45, 72, 55, 88, 66, 95, 76].map((height, index) => (
                  <div className="bar-column" key={index}>
                    <div
                      className="bar"
                      style={{ height: `${height}%` }}
                    ></div>
                    <small>{`0${index + 1}`}</small>
                  </div>
                ))}
              </div>
            </div>
            <p className="sample-note">
              * Illustrative preview only. Actual data will come from the
              connected backend.
            </p>
          </div>
        </section>

        {/* LOGIN */}
        <section className="login-section section-space" id="login">
          <div className="login-decoration"></div>

          <div className="login-message">
            <span className="section-tag">05 — YOUR WORKSPACE</span>
            <h2>
              Ready to make
              <br />
              an <em>impact?</em>
            </h2>
            <p>
              Access your academic workspace and bring your evaluation
              activities together.
            </p>
            <img
              src="https://images.unsplash.com/photo-1498243691581-b145c3f54a5a?w=800"
              alt="Modern academic library"
            />
          </div>

          <div className="login-card">
            <div className="login-top">
              <div className="login-logo">C</div>
              <span>ACADEMIC PORTAL</span>
            </div>

            <h2>
              Welcome
              <br />
              <em>Back.</em>
            </h2>
            <p className="login-sub">
              Sign in to continue to your workspace.
            </p>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                alert(
                  "Login interface ready. Backend authentication is not connected yet."
                );
              }}
            >
              <label htmlFor="email">EMAIL ADDRESS</label>
              <input
                id="email"
                type="email"
                placeholder="name@college.edu"
                required
              />

              <label htmlFor="password">PASSWORD</label>
              <input
                id="password"
                type="password"
                placeholder="Enter your password"
                required
              />

              <div className="form-options">
                <label className="remember">
                  <input type="checkbox" /> Remember me
                </label>
                <a href="#contact">Need help?</a>
              </div>

              <button className="submit-btn" type="submit">
                Enter Workspace <span>→</span>
              </button>
            </form>

            <div className="secure">✦ &nbsp; SECURE ACCESS &nbsp; ✦</div>
            <div className="login-bottom">
              Designed for academic excellence ✦
            </div>
          </div>
        </section>
      </main>

      {/* FOOTER */}
      <footer className="footer" id="contact">
        <div className="footer-main">
          <div>
            <a className="brand footer-brand" href="#home">
              CIE<span>FLOW</span><i>✦</i>
            </a>
            <p>
              Transforming academic data
              <br />
              into meaningful outcomes.
            </p>
          </div>

          <div className="footer-links">
            <strong>EXPLORE</strong>
            <a href="#home">Home</a>
            <a href="#about">About</a>
            <a href="#features">Features</a>
            <a href="#process">How it works</a>
          </div>

          <div className="footer-links">
            <strong>PLATFORM</strong>
            <a href="#outcomes">Academic insights</a>
            <a href="#login">Sign in</a>
            <a href="#contact">Contact</a>
          </div>
        </div>

        <div className="footer-bottom">
          <span>© 2026 CIEFLOW. ALL RIGHTS RESERVED.</span>
          <span>BUILT FOR ACADEMIC EXCELLENCE ✦</span>
        </div>
      </footer>
    </div>
  );
}

export default App;