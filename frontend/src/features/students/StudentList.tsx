import { useState, type FormEvent } from "react";

interface Student {
  id: number;
  usn: string;
  name: string;
  department: string;
  program: string;
  email: string;
}

type StudentForm = Omit<Student, "id">;

const emptyForm: StudentForm = {
  usn: "",
  name: "",
  department: "",
  program: "",
  email: "",
};

export default function StudentList() {
  const [students, setStudents] = useState<Student[]>([]);
  const [form, setForm] = useState<StudentForm>(emptyForm);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [error, setError] = useState("");

  function handleChange(e: React.ChangeEvent<HTMLInputElement>) {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
  }

  function resetForm() {
    setForm(emptyForm);
    setEditingId(null);
    setError("");
  }

  function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();

    const cleaned: StudentForm = {
      usn: form.usn.trim().toUpperCase(),
      name: form.name.trim(),
      department: form.department.trim(),
      program: form.program.trim(),
      email: form.email.trim(),
    };

    // Reject whitespace-only values and duplicate USNs
    if (!cleaned.usn || !cleaned.name || !cleaned.department || !cleaned.program) {
      setError("Please fill in all required fields.");
      return;
    }
    const duplicate = students.some(
      (s) => s.usn === cleaned.usn && s.id !== editingId
    );
    if (duplicate) {
      setError(`A student with USN ${cleaned.usn} already exists.`);
      return;
    }

    if (editingId !== null) {
      setStudents((prev) =>
        prev.map((s) => (s.id === editingId ? { ...s, ...cleaned } : s))
      );
    } else {
      setStudents((prev) => [...prev, { id: Date.now(), ...cleaned }]);
    }

    resetForm();
  }

  function handleEdit(student: Student) {
    const { id, ...rest } = student;
    setForm(rest);
    setEditingId(id);
    setError("");
  }

  function handleDelete(id: number) {
    setStudents((prev) => prev.filter((s) => s.id !== id));
    // If the student being edited is deleted, clear the form
    if (editingId === id) resetForm();
  }

  const isEditing = editingId !== null;

  return (
    <div className="student-page">
      <h1>Student Management</h1>
      <p>Add, update and manage student records.</p>

      <h2>{isEditing ? "Update Student" : "Add New Student"}</h2>

      <form onSubmit={handleSubmit}>
        <input name="usn" placeholder="USN" value={form.usn}
          onChange={handleChange} required />
        <input name="name" placeholder="Student Name" value={form.name}
          onChange={handleChange} required />
        <input name="department" placeholder="Department" value={form.department}
          onChange={handleChange} required />
        <input name="program" placeholder="Program" value={form.program}
          onChange={handleChange} required />
        <input name="email" type="email" placeholder="Email" value={form.email}
          onChange={handleChange} />

        <button type="submit">{isEditing ? "Update Student" : "Add Student"}</button>
        {isEditing && (
          <button type="button" onClick={resetForm}>Cancel</button>
        )}
        {error && <p role="alert" style={{ color: "crimson" }}>{error}</p>}
      </form>

      <h2>Student List ({students.length})</h2>

      <table>
        <thead>
          <tr>
            <th>USN</th>
            <th>Name</th>
            <th>Department</th>
            <th>Program</th>
            <th>Email</th>
            <th>Actions</th>
          </tr>
        </thead>
        <tbody>
          {students.map((student) => (
            <tr key={student.id}>
              <td>{student.usn}</td>
              <td>{student.name}</td>
              <td>{student.department}</td>
              <td>{student.program}</td>
              <td>{student.email}</td>
              <td>
                <button type="button" onClick={() => handleEdit(student)}>Edit</button>
                <button type="button" onClick={() => handleDelete(student.id)}>Delete</button>
              </td>
            </tr>
          ))}

          {students.length === 0 && (
            <tr>
              <td colSpan={6}>No students added yet.</td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  );
}